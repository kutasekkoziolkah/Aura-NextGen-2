// Package octomind relays the Octomind coding agent (https://github.com/muvon/octomind) to the app.
//
// Octomind is a single Rust binary. A turn is one `octomind run --name <session> --format jsonl` process: its stdin
// receives the prompt, and its stdout streams NDJSON events (an `assistant` event per completed step and a final
// `cost` event). The bridge forwards those lines to the app over HTTP, so the phone never runs Rust itself. Sessions
// continue by resuming the same name; stopping a turn cancels its process.
package octomind

import (
	"bufio"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"syscall"
	"time"
)

const (
	// a cold Rust start plus the first model call can be slow on a phone
	turnTimeout = 15 * time.Minute
	// release archives are signed with a .sha256 sidecar; never install an unverified binary
	releaseBase = "https://github.com/muvon/octomind/releases"
	maxLogLines = 200
)

// Manager owns Octomind processes and the install job. It is the sole HTTP handler mounted under /api/octomind/.
type Manager struct {
	mu           sync.Mutex
	homeDir      string
	workspaceDir string
	customBin    string
	// session id -> running turn; a second message on the same session replaces the old process
	turns map[string]*turnProc
	job   *installJob
	logs  []string
}

type turnProc struct {
	cancel context.CancelFunc
	cmd    *exec.Cmd
}

// chatRequest is one message sent from the app.
type chatRequest struct {
	SessionID   string `json:"session_id"`
	Message     string `json:"message"`
	Model       string `json:"model,omitempty"`
	ProjectPath string `json:"project_path,omitempty"`
}

// NewManager creates a manager. homeDir is where the binary and sessions live; workspaceDir is the default cwd.
func NewManager(homeDir, workspaceDir, customBin string) *Manager {
	return &Manager{
		homeDir:      homeDir,
		workspaceDir: workspaceDir,
		customBin:    customBin,
		turns:        make(map[string]*turnProc),
	}
}

func (m *Manager) addLog(line string) {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.logs = append(m.logs, line)
	if len(m.logs) > maxLogLines {
		m.logs = m.logs[len(m.logs)-maxLogLines:]
	}
}

func (m *Manager) recentLogs(n int) []string {
	m.mu.Lock()
	defer m.mu.Unlock()
	if n <= 0 || n > len(m.logs) {
		n = len(m.logs)
	}
	out := make([]string, 0, n)
	out = append(out, m.logs[len(m.logs)-n:]...)
	return out
}

// binaryDir is the install destination, matching Octomind's own install.sh default.
func (m *Manager) binaryDir() string {
	return filepath.Join(m.homeDir, ".local", "bin")
}

func (m *Manager) binaryPath() string {
	return filepath.Join(m.binaryDir(), "octomind")
}

// ResolveBinary returns the binary to run, or an error naming the install action.
func (m *Manager) ResolveBinary() (string, error) {
	if m.customBin != "" {
		if p, err := exec.LookPath(m.customBin); err == nil {
			return p, nil
		}
		if isExecutable(m.customBin) {
			return m.customBin, nil
		}
	}
	if isExecutable(m.binaryPath()) {
		return m.binaryPath(), nil
	}
	if p, err := exec.LookPath("octomind"); err == nil {
		return p, nil
	}
	return "", fmt.Errorf("octomind is not installed on the server")
}

func isExecutable(path string) bool {
	st, err := os.Stat(path)
	return err == nil && !st.IsDir() && st.Mode()&0111 != 0
}

// releaseTarget maps the bridge's platform to an Octomind release asset target. Only static Linux builds are used;
// they run inside the app's Linux environment without depending on its glibc.
func releaseTarget() (string, error) {
	if runtime.GOOS != "linux" {
		return "", fmt.Errorf("automatic install is supported on Linux only (got %s)", runtime.GOOS)
	}
	switch runtime.GOARCH {
	case "arm64":
		return "aarch64-unknown-linux-musl", nil
	case "amd64":
		return "x86_64-unknown-linux-musl", nil
	default:
		return "", fmt.Errorf("no Octomind release for %s/%s", runtime.GOOS, runtime.GOARCH)
	}
}

// ServeHTTP routes /api/octomind/{status,models,cli/*,chat,stop}.
func (m *Manager) ServeHTTP(w http.ResponseWriter, r *http.Request) {
	writeJSON := func(v interface{}) {
		w.Header().Set("Content-Type", "application/json")
		_ = json.NewEncoder(w).Encode(v)
	}
	fail := func(code int, msg string) {
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(code)
		_ = json.NewEncoder(w).Encode(map[string]interface{}{"success": false, "error": msg})
	}

	path := strings.Trim(strings.TrimPrefix(r.URL.Path, "/api/octomind"), "/")
	switch {
	case path == "status" && r.Method == http.MethodGet:
		m.handleStatus(w, writeJSON)
	case path == "models" && r.Method == http.MethodGet:
		writeJSON(map[string]interface{}{"success": true, "models": defaultModels()})
	case path == "cli/job" && r.Method == http.MethodGet:
		m.mu.Lock()
		job := m.job.snapshot()
		m.mu.Unlock()
		writeJSON(map[string]interface{}{"success": true, "job": job})
	case strings.HasPrefix(path, "cli/") && r.Method == http.MethodPost:
		action := strings.TrimPrefix(path, "cli/")
		if action != "install" && action != "update" {
			fail(http.StatusBadRequest, "unknown cli action")
			return
		}
		m.mu.Lock()
		running := m.job != nil && m.job.Running
		m.mu.Unlock()
		if running {
			fail(http.StatusConflict, "an install is already running")
			return
		}
		job := newInstallJob(action)
		m.mu.Lock()
		m.job = job
		m.mu.Unlock()
		go m.runInstall(job)
		writeJSON(map[string]interface{}{"success": true, "job": job.snapshot()})
	case path == "stop" && r.Method == http.MethodPost:
		var body struct{ SessionID string `json:"session_id"` }
		if err := json.NewDecoder(io.LimitReader(r.Body, 1<<20)).Decode(&body); err != nil || body.SessionID == "" {
			fail(http.StatusBadRequest, "session_id is required")
			return
		}
		m.stopTurn(body.SessionID)
		writeJSON(map[string]interface{}{"success": true})
	case path == "chat" && r.Method == http.MethodPost:
		var req chatRequest
		if err := json.NewDecoder(io.LimitReader(r.Body, 10<<20)).Decode(&req); err != nil {
			fail(http.StatusBadRequest, "invalid chat request")
			return
		}
		if strings.TrimSpace(req.Message) == "" || req.SessionID == "" {
			fail(http.StatusBadRequest, "session_id and message are required")
			return
		}
		m.handleChat(w, req, fail)
	default:
		fail(http.StatusNotFound, "no such endpoint")
	}
}

func (m *Manager) handleStatus(w http.ResponseWriter, writeJSON func(interface{})) {
	bin, err := m.ResolveBinary()
	status := map[string]interface{}{
		"success":   true,
		"installed": err == nil,
		"running":   m.runningCount(),
		"binary":    bin,
	}
	if err != nil {
		status["error"] = err.Error()
		if _, targetErr := releaseTarget(); targetErr == nil {
			status["installable"] = true
		}
	} else {
		status["version"] = m.version(bin)
	}
	status["logs"] = m.recentLogs(40)
	writeJSON(status)
}

func (m *Manager) runningCount() int {
	m.mu.Lock()
	defer m.mu.Unlock()
	return len(m.turns)
}

func (m *Manager) version(bin string) string {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	out, err := exec.CommandContext(ctx, bin, "--version").CombinedOutput()
	if err != nil {
		return ""
	}
	return strings.TrimSpace(string(out))
}

// defaultModels are the model ids the app offers. Octomind's `auto` picks per job; a `provider:model` id overrides it
// with --model. The provider list is user config, so the picker keeps a small static set and lets the user type any id.
func defaultModels() []map[string]string {
	return []map[string]string{
		{"id": "auto", "display_name": "Auto (Octomind hub)"},
		{"id": "octohub:auto", "display_name": "Octomind hub — auto"},
		{"id": "anthropic:claude-sonnet-4-5", "display_name": "Anthropic — Claude Sonnet"},
		{"id": "openrouter:auto", "display_name": "OpenRouter — auto"},
	}
}

// handleChat streams one turn. Each stdout line from Octomind is forwarded as one NDJSON line so the app can update
// the chat while the agent still works; the stream ends with a `done` event carrying the process exit status.
func (m *Manager) handleChat(w http.ResponseWriter, req chatRequest, fail func(int, string)) {
	bin, err := m.ResolveBinary()
	if err != nil {
		fail(http.StatusServiceUnavailable, err.Error())
		return
	}
	cwd := req.ProjectPath
	if cwd == "" {
		cwd = m.workspaceDir
	}
	if st, err := os.Stat(cwd); err != nil || !st.IsDir() {
		cwd = m.workspaceDir
	}

	args := []string{"run", "--name", req.SessionID, "--format", "jsonl"}
	if req.Model != "" && req.Model != "auto" {
		args = append(args, "--model", req.Model)
	}
	ctx, cancel := context.WithTimeout(context.Background(), turnTimeout)
	cmd := exec.CommandContext(ctx, bin, args...)
	cmd.Dir = cwd
	cmd.SysProcAttr = &syscall.SysProcAttr{Setpgid: true}
	stdin, err := cmd.StdinPipe()
	if err != nil {
		cancel()
		fail(http.StatusInternalServerError, err.Error())
		return
	}
	stdout, err := cmd.StdoutPipe()
	if err != nil {
		cancel()
		fail(http.StatusInternalServerError, err.Error())
		return
	}
	cmd.Stderr = &logWriter{add: m.addLog}

	m.mu.Lock()
	if old := m.turns[req.SessionID]; old != nil {
		old.cancel()
	}
	m.turns[req.SessionID] = &turnProc{cancel: cancel, cmd: cmd}
	m.mu.Unlock()
	defer func() {
		cancel()
		m.mu.Lock()
		if cur := m.turns[req.SessionID]; cur != nil && cur.cmd == cmd {
			delete(m.turns, req.SessionID)
		}
		m.mu.Unlock()
	}()

	if err := cmd.Start(); err != nil {
		fail(http.StatusInternalServerError, fmt.Sprintf("could not start octomind: %v", err))
		return
	}
	_, writeErr := io.WriteString(stdin, req.Message)
	_ = stdin.Close()
	if writeErr != nil {
		m.addLog("octomind stdin: " + writeErr.Error())
	}

	flusher, _ := w.(http.Flusher)
	w.Header().Set("Content-Type", "application/x-ndjson")
	w.Header().Set("Cache-Control", "no-cache")
	w.WriteHeader(http.StatusOK)

	scanner := bufio.NewScanner(stdout)
	scanner.Buffer(make([]byte, 64*1024), 4*1024*1024)
	for scanner.Scan() {
		line := scanner.Bytes()
		if len(line) == 0 {
			continue
		}
		// Octomind's own lines are already JSON; forward them untouched, one per line.
		if _, err := w.Write(append(append([]byte(nil), line...), '\n')); err != nil {
			break
		}
		if flusher != nil {
			flusher.Flush()
		}
	}
	// Wait after EOF so ExitCode is available; a killed/cancelled process must not hang the response.
	cmd.Wait()
	exit := cmd.ProcessState.ExitCode()
	done := map[string]interface{}{"type": "done", "exit_code": exit}
	if exit != 0 {
		done["error"] = "octomind exited with code " + fmt.Sprint(exit)
	}
	data, _ := json.Marshal(done)
	_, _ = w.Write(append(data, '\n'))
	if flusher != nil {
		flusher.Flush()
	}
}

func (m *Manager) stopTurn(sessionID string) {
	m.mu.Lock()
	tp := m.turns[sessionID]
	m.mu.Unlock()
	if tp == nil {
		return
	}
	tp.cancel()
	if tp.cmd != nil && tp.cmd.Process != nil {
		// kill the whole group: Octomind spawns MCP servers and shells of its own
		_ = syscall.Kill(-tp.cmd.Process.Pid, syscall.SIGKILL)
	}
}

// logWriter keeps stderr lines bounded; Octomind writes progress there even in jsonl mode.
type logWriter struct {
	add func(string)
}

func (l *logWriter) Write(p []byte) (int, error) {
	for _, line := range strings.Split(strings.TrimSpace(string(p)), "\n") {
		if line != "" {
			l.add(line)
		}
	}
	return len(p), nil
}
