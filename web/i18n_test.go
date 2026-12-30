package web

import (
	"encoding/json"
	"fmt"
	"io/fs"
	"maps"
	"regexp"
	"slices"
	"strings"
	"testing"
)

// Names and code that read the same in every language.
var untranslated = regexp.MustCompile(`^(music|diary|musicdiary|TMDB|Last\.fm|ListenBrainz|MusicBrainz ↗|Deezer ↗|Wikipedia ↗|LB|fm|SVG|PNG|JPEG|hex|HTTP|@?\{\d\}.?|\{0\}/trakt|\{\{\w+\}\}|[SE]\d+)$|="|^#( |$)|curl `)

// Every text of the interface needs a translation, and every translation a
// text. See web/static/i18n.js for how texts are marked.
func TestTranslations(t *testing.T) {
	used := map[string]bool{}
	files, _ := fs.Glob(FS, "static/*.js")
	for _, name := range files {
		if name == "static/i18n.js" || name == "static/de.js" {
			continue
		}
		src, _ := FS.ReadFile(name)
		s := &scanner{src: string(src), found: func(key string) { used[key] = true }}
		s.code(false)
		if s.pos < len(s.src) {
			t.Fatalf("%s: stopped at %.60q", name, s.src[s.pos:])
		}
	}
	page, _ := FS.ReadFile("static/index.html")
	_, body, _ := strings.Cut(string(page), "<body")
	body, _, _ = strings.Cut("<body"+body, "<script")
	markup(body, func(key string) { used[key] = true })

	src, err := FS.ReadFile("static/de.js")
	if err != nil {
		t.Fatal(err)
	}
	_, list, _ := strings.Cut(string(src), "translation = ")
	var german struct{ Text, Dynamic map[string]any }
	if err := json.Unmarshal([]byte(strings.TrimSuffix(strings.TrimSpace(list), ";")), &german); err != nil {
		t.Fatal(err)
	}
	placeholders := regexp.MustCompile(`\{\d\}`)
	for _, key := range slices.Sorted(maps.Keys(used)) {
		text, ok := german.Text[key]
		if _, dynamic := german.Dynamic[key]; ok || dynamic {
			if text, ok := text.(string); ok {
				a, b := placeholders.FindAllString(key, -1), placeholders.FindAllString(text, -1)
				slices.Sort(b)
				if !slices.Equal(a, b) {
					t.Errorf("de: %q has other values than %q", text, key)
				}
			}
			continue
		}
		if !untranslated.MatchString(key) {
			t.Errorf("de: missing %q", key)
		}
	}
	for key := range german.Text {
		if !used[key] {
			t.Errorf("de: %q is not used", key)
		}
	}
}

var (
	letters    = regexp.MustCompile(`\pL`)
	value      = regexp.MustCompile("\x00")
	spaces     = regexp.MustCompile(`\s+`)
	tags       = regexp.MustCompile(`<[^>]*>?|[^<]+`)
	attributes = regexp.MustCompile(`\b(?:title|placeholder|aria-label|alt)="([^"]+)"`)
	dots       = regexp.MustCompile(`\s*·\s*`)
)

func phrase(text string, found func(string)) {
	n := -1
	key := value.ReplaceAllStringFunc(spaces.ReplaceAllString(strings.TrimSpace(text), " "), func(string) string {
		n++
		return fmt.Sprintf("{%d}", n)
	})
	if letters.MatchString(key) {
		found(strings.ReplaceAll(key, "&amp;", "&"))
	}
}

// markup splits a template like trMarkup in i18n.js. Values are zero bytes.
func markup(text string, found func(string)) {
	for _, part := range tags.FindAllString(text, -1) {
		if part[0] == '<' {
			for _, m := range attributes.FindAllStringSubmatch(part, -1) {
				phrase(m[1], found)
			}
			continue
		}
		for _, text := range dots.Split(part, -1) {
			phrase(text, found)
		}
	}
}

// scanner reads just enough JavaScript to find the marked texts.
type scanner struct {
	src   string
	pos   int
	found func(string)
}

var (
	word     = regexp.MustCompile(`[\w$]+$`)
	operator = regexp.MustCompile(`(?:^|[(,=:\[!&|?{};+\n]|=>|return)\s*$`)
)

// code reads up to the end, or up to the brace that closes a template value.
func (s *scanner) code(nested bool) {
	type frame struct {
		call string
		arg  int
	}
	stack := []frame{{}}
	for s.pos < len(s.src) {
		before, rest := s.src[:s.pos], s.src[s.pos:]
		top := &stack[len(stack)-1]
		switch c := rest[0]; {
		case strings.HasPrefix(rest, "//"):
			s.pos += strings.IndexByte(rest, '\n')
		case strings.HasPrefix(rest, "/*"):
			s.pos += strings.Index(rest, "*/") + 2
		case c == '/' && operator.MatchString(before[max(0, len(before)-20):]):
			s.pos++
			for class := false; class || s.src[s.pos] != '/'; s.pos++ {
				switch s.src[s.pos] {
				case '\\':
					s.pos++
				case '[':
					class = true
				case ']':
					class = false
				}
			}
			s.pos++
		case c == '\'' || c == '"':
			start := s.pos + 1
			for s.pos++; s.src[s.pos] != c; s.pos++ {
				if s.src[s.pos] == '\\' {
					s.pos++
				}
			}
			// Comparisons and lookups inside tr() are not texts.
			text := strings.ReplaceAll(s.src[start:s.pos], `\'`, `'`)
			s.pos++
			after := strings.TrimSpace(s.src[s.pos:min(len(s.src), s.pos+4)])
			if !strings.HasSuffix(strings.TrimSpace(before), "+") && !strings.HasPrefix(after, "+") &&
				(top.call == "tr" && top.arg == 0 || top.call == "plural" && top.arg == 1) {
				s.found(text)
			}
		case c == '`':
			tag := word.FindString(before[max(0, len(before)-20):])
			text := s.template()
			switch tag {
			case "html":
				markup(text, s.found)
			case "tr":
				n := -1
				s.found(value.ReplaceAllStringFunc(text, func(string) string { n++; return fmt.Sprintf("{%d}", n) }))
			}
		case strings.IndexByte("([{", c) >= 0:
			call := ""
			if c == '(' {
				call = word.FindString(before[max(0, len(before)-40):])
			}
			stack = append(stack, frame{call: call})
			s.pos++
		case strings.IndexByte(")]}", c) >= 0:
			if len(stack) == 1 {
				if nested {
					return
				}
				panic("unbalanced " + before[max(0, len(before)-80):])
			}
			stack = stack[:len(stack)-1]
			s.pos++
		default:
			if c == ',' {
				top.arg++
			}
			s.pos++
		}
	}
}

// template returns the text of a template with a zero byte for each value.
func (s *scanner) template() string {
	var out strings.Builder
	for s.pos++; s.src[s.pos] != '`'; {
		switch {
		case s.src[s.pos] == '\\':
			out.WriteByte(s.src[s.pos+1])
			s.pos += 2
		case strings.HasPrefix(s.src[s.pos:], "${"):
			s.pos += 2
			s.code(true)
			s.pos++
			out.WriteByte(0)
		default:
			out.WriteByte(s.src[s.pos])
			s.pos++
		}
	}
	s.pos++
	return out.String()
}
