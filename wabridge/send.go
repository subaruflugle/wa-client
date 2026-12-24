package wabridge

import (
	"bytes"
	"image"
	_ "image/jpeg"
	_ "image/png"
	"os"
	"path/filepath"
	"strings"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/proto/waE2E"
	"go.mau.fi/whatsmeow/types"
	"google.golang.org/protobuf/proto"
)

// SendText sends a plain text message. Returns the message id or "err: ...".
func (c *Client) SendText(jid, text string) string {
	cli := c.client()
	if cli == nil {
		return "err: not started"
	}
	to, err := types.ParseJID(jid)
	if err != nil {
		return "err: bad jid"
	}
	resp, err := cli.SendMessage(c.ctx, to, &waE2E.Message{Conversation: proto.String(text)})
	if err != nil {
		return "err: " + err.Error()
	}
	return string(resp.ID)
}

// SendImage uploads and sends a JPEG or PNG.
func (c *Client) SendImage(jid, path, caption string) string {
	cli := c.client()
	if cli == nil {
		return "err: not started"
	}
	to, err := types.ParseJID(jid)
	if err != nil {
		return "err: bad jid"
	}
	data, err := os.ReadFile(path)
	if err != nil {
		return "err: read: " + err.Error()
	}
	cfg, _, err := image.DecodeConfig(bytes.NewReader(data))
	if err != nil {
		return "err: image: " + err.Error()
	}
	up, err := cli.Upload(c.ctx, data, whatsmeow.MediaImage)
	if err != nil {
		return "err: upload: " + err.Error()
	}
	msg := &waE2E.Message{ImageMessage: &waE2E.ImageMessage{
		URL:           proto.String(up.URL),
		DirectPath:    proto.String(up.DirectPath),
		MediaKey:      up.MediaKey,
		FileEncSHA256: up.FileEncSHA256,
		FileSHA256:    up.FileSHA256,
		FileLength:    proto.Uint64(up.FileLength),
		Mimetype:      proto.String(mimeFor(path)),
		Caption:       proto.String(caption),
		Width:         proto.Uint32(uint32(cfg.Width)),
		Height:        proto.Uint32(uint32(cfg.Height)),
	}}
	resp, err := cli.SendMessage(c.ctx, to, msg)
	if err != nil {
		return "err: " + err.Error()
	}
	return string(resp.ID)
}

// SendAudio sends a voice note (ptt=true) or a plain audio file.
func (c *Client) SendAudio(jid, path string, ptt bool, seconds int) string {
	cli := c.client()
	if cli == nil {
		return "err: not started"
	}
	to, err := types.ParseJID(jid)
	if err != nil {
		return "err: bad jid"
	}
	data, err := os.ReadFile(path)
	if err != nil {
		return "err: read: " + err.Error()
	}
	up, err := cli.Upload(c.ctx, data, whatsmeow.MediaAudio)
	if err != nil {
		return "err: upload: " + err.Error()
	}
	msg := &waE2E.Message{AudioMessage: &waE2E.AudioMessage{
		URL:           proto.String(up.URL),
		DirectPath:    proto.String(up.DirectPath),
		MediaKey:      up.MediaKey,
		FileEncSHA256: up.FileEncSHA256,
		FileSHA256:    up.FileSHA256,
		FileLength:    proto.Uint64(up.FileLength),
		Mimetype:      proto.String(mimeFor(path)),
		PTT:           proto.Bool(ptt),
		Seconds:       proto.Uint32(uint32(seconds)),
	}}
	resp, err := cli.SendMessage(c.ctx, to, msg)
	if err != nil {
		return "err: " + err.Error()
	}
	return string(resp.ID)
}

func mimeFor(path string) string {
	switch strings.ToLower(filepath.Ext(path)) {
	case ".jpg", ".jpeg":
		return "image/jpeg"
	case ".png":
		return "image/png"
	case ".webp":
		return "image/webp"
	case ".ogg", ".opus":
		return "audio/ogg; codecs=opus"
	case ".m4a":
		return "audio/mp4"
	case ".mp4":
		return "video/mp4"
	default:
		return "application/octet-stream"
	}
}
