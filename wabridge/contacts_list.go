package wabridge

import (
	"encoding/json"
	"sort"
)

// Contacts returns the address book as JSON: [{"jid":..,"name":..}, ...]
// sorted by name. Contacts without any name are skipped.
func (c *Client) Contacts() string {
	cli := c.client()
	if cli == nil {
		return "[]"
	}
	all, err := cli.Store.Contacts.GetAllContacts(c.ctx)
	if err != nil {
		return "[]"
	}
	type row struct {
		JID  string `json:"jid"`
		Name string `json:"name"`
	}
	out := make([]row, 0, len(all))
	for jid, info := range all {
		name := info.FullName
		if name == "" {
			name = info.FirstName
		}
		if name == "" {
			name = info.PushName
		}
		if name == "" {
			name = info.BusinessName
		}
		if name == "" {
			continue
		}
		out = append(out, row{JID: jid.String(), Name: name})
	}
	sort.Slice(out, func(i, j int) bool { return out[i].Name < out[j].Name })
	b, err := json.Marshal(out)
	if err != nil {
		return "[]"
	}
	return string(b)
}
