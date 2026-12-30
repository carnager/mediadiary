package server

import (
	"errors"
	"net/http"
	"slices"
	"strings"

	"musicdiary/internal/store"
)

// Languages of the web interface. web/static has a file with the texts for
// each one except English.
var uiLanguages = []string{"en", "de"}

// uiLanguage is the choice of the account, or else the first supported
// language the browser asks for.
func (s *Server) uiLanguage(r *http.Request, u *store.User) string {
	if u != nil {
		if lang := s.st.UserLanguages(u.ID).Interface; slices.Contains(uiLanguages, lang) {
			return lang
		}
	}
	// Browsers send the languages in order of preference.
	for tag := range strings.SplitSeq(r.Header.Get("Accept-Language"), ",") {
		tag, _, _ = strings.Cut(strings.TrimSpace(tag), ";")
		tag, _, _ = strings.Cut(strings.ToLower(tag), "-")
		if slices.Contains(uiLanguages, tag) {
			return tag
		}
	}
	return "en"
}

// userModules lists the modules an account uses, in the order of the server.
func (s *Server) userModules(uid int64) []string {
	hidden, _ := s.st.HiddenModules(uid)
	used := slices.DeleteFunc(slices.Clone(s.modules), func(name string) bool { return hidden[name] })
	if len(used) == 0 {
		// The server no longer runs the module this account had chosen.
		return s.modules
	}
	return used
}

func (s *Server) uses(uid int64, module string) bool {
	return slices.Contains(s.userModules(uid), module)
}

var errModules = errors.New("Choose at least one of the enabled diaries")

func (s *Server) parseModules(spec string) ([]string, error) {
	var names []string
	for name := range strings.SplitSeq(spec, ",") {
		if name = strings.TrimSpace(name); !s.Enabled(name) {
			return nil, errModules
		}
		names = append(names, name)
	}
	return names, nil
}

// setModules hides the other modules from an account. Their entries stay and
// connected players keep adding to them, but nothing of them is shared.
func (s *Server) setModules(uid int64, names []string) error {
	hidden := map[string]bool{}
	for _, name := range s.modules {
		hidden[name] = !slices.Contains(names, name)
	}
	if hidden["music"] {
		if err := s.st.SetUserPublic(uid, false); err != nil {
			return err
		}
	}
	if hidden["video"] {
		if err := s.video.SetPublic(uid, false, false); err != nil {
			return err
		}
	}
	return s.st.SetHiddenModules(uid, hidden)
}
