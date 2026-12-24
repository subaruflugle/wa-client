package wabridge

import (
	"go.mau.fi/whatsmeow/types"
)

// ContactName returns the saved name, the push name or the business name for a
// contact, whichever exists, and "" when nothing is known.
func (c *Client) ContactName(jid string) string {
	cli := c.client()
	if cli == nil {
		return ""
	}
	parsed, err := types.ParseJID(jid)
	if err != nil {
		return ""
	}
	info, err := cli.Store.Contacts.GetContact(c.ctx, parsed)
	if err != nil {
		return ""
	}
	if info.FullName != "" {
		return info.FullName
	}
	if info.FirstName != "" {
		return info.FirstName
	}
	if info.PushName != "" {
		return info.PushName
	}
	return info.BusinessName
}

// GroupName returns a group's subject, or "" when it is not available.
func (c *Client) GroupName(jid string) string {
	cli := c.client()
	if cli == nil {
		return ""
	}
	parsed, err := types.ParseJID(jid)
	if err != nil {
		return ""
	}
	info, err := cli.GetGroupInfo(c.ctx, parsed)
	if err != nil || info == nil {
		return ""
	}
	return info.Name
}

// SubscribePresence asks WhatsApp to send presence updates for this contact.
func (c *Client) SubscribePresence(jid string) string {
	cli := c.client()
	if cli == nil {
		return "err: not started"
	}
	parsed, err := types.ParseJID(jid)
	if err != nil {
		return "err: bad jid"
	}
	if err := cli.SubscribePresence(c.ctx, parsed); err != nil {
		return "err: " + err.Error()
	}
	return ""
}
