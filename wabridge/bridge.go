// Package wabridge is the on-device WhatsApp engine used by WChat.
// It exposes a deliberately small, JSON-only surface so the Android side
// never has to touch Go types directly.
package wabridge

import (
	"context"
	"encoding/json"
	"os"
	"path/filepath"
	"sync"
	"time"

	_ "github.com/mattn/go-sqlite3"
	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/store/sqlstore"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
	waLog "go.mau.fi/whatsmeow/util/log"
)

// Client owns the WhatsApp session. One Client per app process.
type Client struct {
	mu      sync.Mutex
	queue   []string
	notify  chan struct{}
	cli     *whatsmeow.Client
	ctx     context.Context
	dataDir string
}

// NewClient prepares the engine. Nothing connects until Start is called.
func NewClient(dataDir string) *Client {
	return &Client{
		notify:  make(chan struct{}, 1),
		ctx:     context.Background(),
		dataDir: dataDir,
	}
}

func (c *Client) client() *whatsmeow.Client {
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.cli
}

// Start opens the session database and connects when a device is already paired.
// It returns "" on success or a message starting with "err:".
func (c *Client) Start() string {
	c.mu.Lock()
	if c.cli != nil {
		c.mu.Unlock()
		return ""
	}
	c.mu.Unlock()

	if err := os.MkdirAll(filepath.Join(c.dataDir, "media"), 0o700); err != nil {
		return "err: datadir: " + err.Error()
	}
	dbPath := filepath.Join(c.dataDir, "wa.db")
	container, err := sqlstore.New(c.ctx, "sqlite3", "file:"+dbPath+"?_foreign_keys=on&_busy_timeout=5000", waLog.Noop)
	if err != nil {
		return "err: db: " + err.Error()
	}
	device, err := container.GetFirstDevice(c.ctx)
	if err != nil {
		return "err: device: " + err.Error()
	}
	cli := whatsmeow.NewClient(device, waLog.Noop)
	cli.AddEventHandler(c.handleEvent)
	cli.EnableAutoReconnect = true

	c.mu.Lock()
	c.cli = cli
	c.mu.Unlock()

	if cli.Store.ID != nil {
		go func() {
			if err := cli.Connect(); err != nil {
				c.emit(map[string]interface{}{"type": "error", "message": err.Error()})
			}
		}()
	}
	return ""
}

// PairQR starts QR pairing; codes arrive as {"type":"qr","code":...} events.
func (c *Client) PairQR() string {
	cli := c.client()
	if cli == nil {
		return "err: not started"
	}
	if cli.Store.ID != nil {
		return "err: already paired"
	}
	ch, err := cli.GetQRChannel(c.ctx)
	if err != nil {
		return "err: " + err.Error()
	}
	if err := cli.Connect(); err != nil {
		return "err: " + err.Error()
	}
	go func() {
		for item := range ch {
			switch item.Event {
			case whatsmeow.QRChannelEventCode:
				c.emit(map[string]interface{}{"type": "qr", "code": item.Code})
			case "success":
				c.emit(map[string]interface{}{"type": "pair_success"})
			default:
				c.emit(map[string]interface{}{"type": "pair_error", "message": item.Event})
			}
		}
	}()
	return ""
}

// PairPhone asks WhatsApp for an 8 character linking code for this phone number.
func (c *Client) PairPhone(phone string) string {
	cli := c.client()
	if cli == nil {
		return "err: not started"
	}
	if cli.Store.ID != nil {
		return "err: already paired"
	}
	ch, err := cli.GetQRChannel(c.ctx)
	if err != nil {
		return "err: " + err.Error()
	}
	if err := cli.Connect(); err != nil {
		return "err: " + err.Error()
	}
	go func() {
		first := true
		for item := range ch {
			if item.Event == whatsmeow.QRChannelEventCode {
				if first {
					first = false
					code, perr := cli.PairPhone(c.ctx, phone, true, whatsmeow.PairClientChrome, "Chrome (Linux)")
					if perr != nil {
						c.emit(map[string]interface{}{"type": "pair_error", "message": perr.Error()})
					} else {
						c.emit(map[string]interface{}{"type": "pair_code", "code": code})
					}
				}
				continue
			}
			if item.Event == "success" {
				c.emit(map[string]interface{}{"type": "pair_success"})
				continue
			}
			c.emit(map[string]interface{}{"type": "pair_error", "message": item.Event})
		}
	}()
	return ""
}

// PollEvent returns the next queued event as JSON, or "" when the timeout passes.
func (c *Client) PollEvent(timeoutMs int) string {
	deadline := time.Now().Add(time.Duration(timeoutMs) * time.Millisecond)
	for {
		c.mu.Lock()
		if len(c.queue) > 0 {
			next := c.queue[0]
			c.queue = c.queue[1:]
			c.mu.Unlock()
			return next
		}
		c.mu.Unlock()

		wait := time.Until(deadline)
		if wait <= 0 {
			return ""
		}
		select {
		case <-c.notify:
		case <-time.After(wait):
		}
	}
}

func (c *Client) emit(v map[string]interface{}) {
	b, err := json.Marshal(v)
	if err != nil {
		return
	}
	c.mu.Lock()
	c.queue = append(c.queue, string(b))
	if len(c.queue) > 500 {
		c.queue = c.queue[len(c.queue)-500:]
	}
	c.mu.Unlock()
	select {
	case c.notify <- struct{}{}:
	default:
	}
}

// Logout unlinks this device and deletes the local session.
func (c *Client) Logout() string {
	cli := c.client()
	if cli == nil {
		return "err: not started"
	}
	if err := cli.Logout(c.ctx); err != nil {
		return "err: " + err.Error()
	}
	return ""
}

// IsConnected reports whether the socket is up.
func (c *Client) IsConnected() bool {
	cli := c.client()
	if cli == nil {
		return false
	}
	return cli.IsConnected()
}

// SelfJID returns this device's own address, or "" when not paired.
func (c *Client) SelfJID() string {
	cli := c.client()
	if cli == nil || cli.Store.ID == nil {
		return ""
	}
	return cli.Store.ID.String()
}

// MarkRead marks a message as read.
func (c *Client) MarkRead(chat, id string) string {
	cli := c.client()
	if cli == nil {
		return "err: not started"
	}
	jid, err := types.ParseJID(chat)
	if err != nil {
		return "err: bad jid"
	}
	ids := []types.MessageID{types.MessageID(id)}
	if err := cli.MarkRead(c.ctx, ids, time.Now(), jid, jid); err != nil {
		return "err: " + err.Error()
	}
	return ""
}
