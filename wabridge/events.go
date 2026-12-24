package wabridge

import (
	"os"
	"path/filepath"
	"strings"

	"go.mau.fi/whatsmeow/proto/waE2E"
	"go.mau.fi/whatsmeow/types/events"
)

func (c *Client) handleEvent(evt interface{}) {
	switch v := evt.(type) {
	case *events.Connected:
		c.emit(map[string]interface{}{"type": "connected", "self": c.SelfJID()})
	case *events.Disconnected:
		c.emit(map[string]interface{}{"type": "disconnected"})
	case *events.PairSuccess:
		c.emit(map[string]interface{}{"type": "paired", "self": v.ID.String()})
	case *events.LoggedOut:
		c.emit(map[string]interface{}{"type": "logged_out", "reason": int(v.Reason)})
	case *events.HistorySync:
		c.handleHistory(v)
	case *events.Presence:
		c.emit(map[string]interface{}{
			"type":      "presence",
			"jid":       v.From.String(),
			"online":    !v.Unavailable,
			"last_seen": v.LastSeen.UnixMilli(),
		})
	case *events.Receipt:
		ids := make([]string, 0, len(v.MessageIDs))
		for _, id := range v.MessageIDs {
			ids = append(ids, string(id))
		}
		c.emit(map[string]interface{}{
			"type":    "receipt",
			"chat":    v.Chat.String(),
			"ids":     ids,
			"receipt": string(v.Type),
			"ts":      v.Timestamp.UnixMilli(),
		})
	case *events.Message:
		c.handleMessage(v)
	}
}

func (c *Client) handleHistory(v *events.HistorySync) {
	if v == nil || v.Data == nil {
		return
	}
	for _, conv := range v.Data.GetConversations() {
		jid := conv.GetID()
		if jid == "" {
			continue
		}
		c.emit(map[string]interface{}{
			"type":   "chat",
			"jid":    jid,
			"name":   conv.GetDisplayName(),
			"ts":     int64(conv.GetLastMsgTimestamp()) * 1000,
			"unread": int(conv.GetUnreadCount()),
		})
	}
}

func (c *Client) handleMessage(v *events.Message) {
	msg := v.Message
	if msg == nil {
		return
	}
	inner := msg
	if msg.GetDeviceSentMessage() != nil && msg.GetDeviceSentMessage().GetMessage() != nil {
		inner = msg.GetDeviceSentMessage().GetMessage()
	}

	out := map[string]interface{}{
		"type":      "message",
		"id":        string(v.Info.ID),
		"chat":      v.Info.Chat.String(),
		"chat_user": v.Info.Chat.User,
		"sender":    v.Info.Sender.String(),
		"push_name": v.Info.PushName,
		"from_me":   v.Info.IsFromMe,
		"group":     v.Info.IsGroup,
		"ts":        v.Info.Timestamp.UnixMilli(),
		"kind":      "text",
	}

	switch {
	case inner.GetConversation() != "":
		out["text"] = inner.GetConversation()
	case inner.GetExtendedTextMessage() != nil:
		out["text"] = inner.GetExtendedTextMessage().GetText()
	case inner.GetImageMessage() != nil:
		out["kind"] = "image"
		out["text"] = inner.GetImageMessage().GetCaption()
	case inner.GetVideoMessage() != nil:
		out["kind"] = "video"
		out["text"] = inner.GetVideoMessage().GetCaption()
	case inner.GetAudioMessage() != nil:
		if inner.GetAudioMessage().GetPTT() {
			out["kind"] = "voice"
		} else {
			out["kind"] = "audio"
		}
	case inner.GetStickerMessage() != nil:
		out["kind"] = "sticker"
	case inner.GetDocumentMessage() != nil:
		out["kind"] = "document"
		out["text"] = inner.GetDocumentMessage().GetFileName()
	}

	kind, _ := out["kind"].(string)
	if kind == "image" || kind == "video" || kind == "voice" || kind == "audio" || kind == "sticker" || kind == "document" {
		path, err := c.downloadMedia(inner, string(v.Info.ID), kind)
		if err != nil {
			out["media_error"] = err.Error()
		} else {
			out["media_path"] = path
		}
	}
	c.emit(out)
}

func (c *Client) downloadMedia(msg *waE2E.Message, id, kind string) (string, error) {
	cli := c.client()
	if cli == nil {
		return "", os.ErrInvalid
	}
	data, err := cli.DownloadAny(c.ctx, msg)
	if err != nil {
		return "", err
	}
	ext := ".bin"
	switch kind {
	case "image":
		ext = ".jpg"
	case "video":
		ext = ".mp4"
	case "voice", "audio":
		ext = ".ogg"
	case "sticker":
		ext = ".webp"
	case "document":
		ext = ".doc"
	}
	name := safeName(id) + ext
	path := filepath.Join(c.dataDir, "media", name)
	if err := os.WriteFile(path, data, 0o600); err != nil {
		return "", err
	}
	return path, nil
}

func safeName(s string) string {
	var b strings.Builder
	for _, r := range s {
		if (r >= 'a' && r <= 'z') || (r >= 'A' && r <= 'Z') || (r >= '0' && r <= '9') || r == '-' || r == '_' {
			b.WriteRune(r)
		}
	}
	if b.Len() == 0 {
		return "media"
	}
	return b.String()
}
