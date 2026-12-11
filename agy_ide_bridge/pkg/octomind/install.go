package octomind

import (
	"archive/tar"
	"compress/gzip"
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"time"
)

// installJob is the background release download the app polls through /api/octomind/cli/job.
type installJob struct {
	Kind    string `json:"kind"`
	Running bool   `json:"running"`
	ExitCode int   `json:"exit_code,omitempty"`
	Version string `json:"version,omitempty"`
	Log     string `json:"log"`
	lines   []string
}

func newInstallJob(action string) *installJob {
	return &installJob{Kind: action, Running: true, ExitCode: -1}
}

func (j *installJob) logf(format string, args ...interface{}) {
	j.lines = append(j.lines, fmt.Sprintf(format, args...))
	if len(j.lines) > 200 {
		j.lines = j.lines[len(j.lines)-200:]
	}
	j.Log = strings.Join(j.lines, "\n")
}

func (j *installJob) snapshot() map[string]interface{} {
	if j == nil {
		return nil
	}
	return map[string]interface{}{
		"kind": j.Kind, "running": j.Running, "exit_code": j.ExitCode,
		"version": j.Version, "log": j.Log,
	}
}

func (m *Manager) runInstall(job *installJob) {
	err := m.install(context.Background(), job)
	m.mu.Lock()
	defer m.mu.Unlock()
	job.Running = false
	if err != nil {
		job.ExitCode = 1
		job.logf("failed: %v", err)
	} else {
		job.ExitCode = 0
		job.logf("done")
	}
}

func (m *Manager) install(ctx context.Context, job *installJob) error {
	target, err := releaseTarget()
	if err != nil {
		return err
	}
	client := &http.Client{Timeout: 60 * time.Second}
	tag, err := latestRelease(ctx, client)
	if err != nil {
		return err
	}
	job.Version = tag
	name := fmt.Sprintf("octomind-%s-%s.tar.gz", strings.TrimPrefix(tag, "v"), target)
	base := fmt.Sprintf("%s/download/%s/", releaseBase, tag)

	tmpDir, err := os.MkdirTemp("", "octomind-install-")
	if err != nil {
		return err
	}
	defer os.RemoveAll(tmpDir)
	archive := filepath.Join(tmpDir, name)
	job.logf("downloading %s", name)
	if err := download(ctx, client, base+name, archive); err != nil {
		return err
	}

	// The release publishes a .sha256 sidecar. Refuse to install when it is missing or wrong.
	sumFile := filepath.Join(tmpDir, name+".sha256")
	if err := download(ctx, client, base+name+".sha256", sumFile); err != nil {
		return fmt.Errorf("could not fetch the checksum: %w", err)
	}
	if err := verifyChecksum(archive, sumFile); err != nil {
		return err
	}

	binDir := m.binaryDir()
	if err := os.MkdirAll(binDir, 0o755); err != nil {
		return err
	}
	binPath := m.binaryPath()
	staging := filepath.Join(tmpDir, "octomind")
	if err := extractBinary(archive, staging); err != nil {
		return err
	}
	// Stage in the destination directory: /tmp and $HOME can be different filesystems, so a rename across them
	// would fail with EXDEV. Renaming inside binDir still makes the swap atomic for a running app.
	stagedInBin, err := os.CreateTemp(binDir, ".octomind-*")
	if err != nil {
		return err
	}
	stagedPath := stagedInBin.Name()
	defer os.Remove(stagedPath)
	if err := copyFile(staging, stagedInBin); err != nil {
		return err
	}
	if err := os.Chmod(stagedPath, 0o755); err != nil {
		return err
	}
	if err := os.Rename(stagedPath, binPath); err != nil {
		return fmt.Errorf("could not install into %s: %w", binPath, err)
	}
	job.logf("installed %s", binPath)
	m.addLog("octomind installed: " + tag)
	return nil
}

// latestRelease reads the tag of the newest published release.
func latestRelease(ctx context.Context, client *http.Client) (string, error) {
	req, _ := http.NewRequestWithContext(ctx, http.MethodGet, "https://api.github.com/repos/muvon/octomind/releases/latest", nil)
	req.Header.Set("Accept", "application/vnd.github+json")
	req.Header.Set("User-Agent", "aura-octomind-bridge")
	resp, err := client.Do(req)
	if err != nil {
		return "", err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return "", fmt.Errorf("GitHub returned HTTP %d while looking up the release", resp.StatusCode)
	}
	var body struct {
		TagName string `json:"tag_name"`
	}
	if err := json.NewDecoder(io.LimitReader(resp.Body, 1<<20)).Decode(&body); err != nil {
		return "", err
	}
	if body.TagName == "" {
		return "", fmt.Errorf("the release has no tag")
	}
	return body.TagName, nil
}

func download(ctx context.Context, client *http.Client, url, dest string) error {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, url, nil)
	if err != nil {
		return err
	}
	req.Header.Set("User-Agent", "aura-octomind-bridge")
	resp, err := client.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return fmt.Errorf("HTTP %d for %s", resp.StatusCode, url)
	}
	f, err := os.Create(dest)
	if err != nil {
		return err
	}
	defer f.Close()
	_, err = io.Copy(f, io.LimitReader(resp.Body, 512<<20))
	return err
}

func verifyChecksum(archive, sumFile string) error {
	raw, err := os.ReadFile(sumFile)
	if err != nil {
		return err
	}
	fields := strings.Fields(string(raw))
	if len(fields) == 0 {
		return fmt.Errorf("empty checksum file")
	}
	want := strings.ToLower(fields[0])
	f, err := os.Open(archive)
	if err != nil {
		return err
	}
	defer f.Close()
	h := sha256.New()
	if _, err := io.Copy(h, f); err != nil {
		return err
	}
	got := hex.EncodeToString(h.Sum(nil))
	if got != want {
		return fmt.Errorf("checksum mismatch: got %s, want %s", got, want)
	}
	return nil
}

// copyFile streams src into an already opened destination file and closes it (so the rename sees a complete file).
func copyFile(src string, dst *os.File) error {
	f, err := os.Open(src)
	if err != nil {
		return err
	}
	defer f.Close()
	if _, err := io.Copy(dst, io.LimitReader(f, 512<<20)); err != nil {
		dst.Close()
		return err
	}
	if err := dst.Sync(); err != nil {
		dst.Close()
		return err
	}
	return dst.Close()
}

// extractBinary copies the `octomind` entry out of the release tarball.
func extractBinary(archive, dest string) error {
	f, err := os.Open(archive)
	if err != nil {
		return err
	}
	defer f.Close()
	gz, err := gzip.NewReader(f)
	if err != nil {
		return err
	}
	defer gz.Close()
	tr := tar.NewReader(gz)
	for {
		hdr, err := tr.Next()
		if err == io.EOF {
			break
		}
		if err != nil {
			return err
		}
		if hdr.Typeflag != tar.TypeReg || filepath.Base(hdr.Name) != "octomind" {
			continue
		}
		out, err := os.OpenFile(dest, os.O_CREATE|os.O_WRONLY|os.O_TRUNC, 0o755)
		if err != nil {
			return err
		}
		_, err = io.Copy(out, io.LimitReader(tr, 512<<20))
		closeErr := out.Close()
		if err != nil {
			return err
		}
		return closeErr
	}
	return fmt.Errorf("the archive has no octomind binary")
}
