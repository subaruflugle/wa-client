package wabridge

import (
	"encoding/json"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"time"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/types"
)

type avatarEntry struct {
	path string
	at   time.Time
}

var avatarCache = map[string]avatarEntry{}

// ProfilePic downloads (once) and returns the local path of a contact's
// profile picture, or "" when the contact has none.
func (c *Client) ProfilePic(jid string) string {
	cli := c.client()
	if cli == nil {
		return "err: not started"
	}
	parsed, err := types.ParseJID(jid)
	if err != nil {
		return "err: bad jid"
	}
	c.mu.Lock()
	if e, ok := avatarCache[jid]; ok && time.Since(e.at) < time.Hour {
		path := e.path
		c.mu.Unlock()
		return path
	}
	c.mu.Unlock()

	info, err := cli.GetProfilePictureInfo(c.ctx, parsed, &whatsmeow.GetProfilePictureParams{Preview: false})
	if err != nil || info == nil || info.URL == "" {
		c.mu.Lock()
		avatarCache[jid] = avatarEntry{path: "", at: time.Now()}
		c.mu.Unlock()
		return ""
	}

	dir := filepath.Join(c.dataDir, "avatars")
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return "err: " + err.Error()
	}
	name := safeName(parsed.User) + "_" + safeName(info.ID) + ".jpg"
	path := filepath.Join(dir, name)

	if _, err := os.Stat(path); err != nil {
		httpClient := &http.Client{Timeout: 25 * time.Second}
		resp, err := httpClient.Get(info.URL)
		if err != nil {
			return "err: " + err.Error()
		}
		defer resp.Body.Close()
		data, err := io.ReadAll(resp.Body)
		if err != nil {
			return "err: " + err.Error()
		}
		if err := os.WriteFile(path, data, 0o600); err != nil {
			return "err: " + err.Error()
		}
	}

	c.mu.Lock()
	avatarCache[jid] = avatarEntry{path: path, at: time.Now()}
	c.mu.Unlock()
	return path
}

// UserInfo returns the about text and picture id of a contact as JSON.
func (c *Client) UserInfo(jid string) string {
	cli := c.client()
	if cli == nil {
		return "err: not started"
	}
	parsed, err := types.ParseJID(jid)
	if err != nil {
		return "err: bad jid"
	}
	m, err := cli.GetUserInfo(c.ctx, []types.JID{parsed})
	if err != nil {
		return "err: " + err.Error()
	}
	info := m[parsed]
	out := map[string]interface{}{
		"jid":        parsed.String(),
		"about":      info.Status,
		"picture_id": info.PictureID,
	}
	b, _ := json.Marshal(out)
	return string(b)
}

// SelfInfo returns this account's own number, push name and about as JSON.
func (c *Client) SelfInfo() string {
	cli := c.client()
	if cli == nil || cli.Store.ID == nil {
		return "err: not paired"
	}
	jid := *cli.Store.ID
	out := map[string]interface{}{
		"jid":   jid.String(),
		"name":  cli.Store.PushName,
		"about": "",
	}
	if m, err := cli.GetUserInfo(c.ctx, []types.JID{jid}); err == nil {
		if info, ok := m[jid]; ok {
			out["about"] = info.Status
		}
	}
	b, _ := json.Marshal(out)
	return string(b)
}
