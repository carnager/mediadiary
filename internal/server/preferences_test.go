package server

import (
	"encoding/json"
	"fmt"
	"net/http/httptest"
	"slices"
	"strings"
	"testing"
	"testing/fstest"
	"time"

	"musicdiary/internal/store"
)

func TestInterfaceLanguage(t *testing.T) {
	srv, st := newModuleServer(t, "music,video")
	srv.static = fstest.MapFS{"index.html": {Data: []byte(`<html lang="{{LANG}}">{{TEXTS}}`)}}
	check := func(accept, want string) {
		t.Helper()
		r := httptest.NewRequest("GET", "/", nil)
		r.Header.Set("Accept-Language", accept)
		w := httptest.NewRecorder()
		srv.ServeHTTP(w, r)
		page := w.Body.String()
		if !strings.Contains(page, `lang="`+want+`"`) || strings.Contains(page, "/de.js") != (want == "de") {
			t.Errorf("%q in %q: %s", want, accept, page)
		}
	}
	check("", "en")
	check("de-AT,de;q=0.9,en;q=0.8", "de")
	check("fr-FR,fr;q=0.9,de;q=0.8,en;q=0.7", "de")
	check("en-GB,de;q=0.9", "en")
	diaryRequest(t, srv, "PUT", "/api/settings", `{"language":"xx"}`, "", 400)
	diaryRequest(t, srv, "PUT", "/api/settings", `{"language":"de"}`, "", 200)
	check("en-GB", "de")
	if me := getJSON(t, srv, "/api/me", 200); me["language"] != "de" {
		t.Fatal(me)
	}
	if st.UserLanguages(1) != (store.Languages{Interface: "de"}) {
		t.Fatal(st.UserLanguages(1))
	}
	diaryRequest(t, srv, "PUT", "/api/settings", `{"language":""}`, "", 200)
	check("en-GB", "en")
}

func TestModulesPerUser(t *testing.T) {
	srv, st := newModuleServer(t, "music,video")
	st.SetUserPassword(1, HashPassword("password"))
	alice, err := st.CreateUser("alice", HashPassword("alicepass"), false)
	if err != nil {
		t.Fatal(err)
	}
	if _, err := st.AddListens(t.Context(), alice.ID, []store.ListenInput{{Artist: "Artist", Track: "Song", ListenedAt: time.Now().Unix() - 60}}); err != nil {
		t.Fatal(err)
	}
	admin, session := loginUser(t, srv, "me", "password"), loginUser(t, srv, "alice", "alicepass")
	request := func(method, path, body string, status int) map[string]any {
		t.Helper()
		user := session
		if strings.HasPrefix(path, "/api/users") {
			user = admin
		}
		res := authedReq(srv, method, path, body, user)
		if res.Code != status {
			t.Fatalf("%s %s: %d %s", method, path, res.Code, res.Body)
		}
		var out map[string]any
		json.Unmarshal(res.Body.Bytes(), &out)
		return out
	}
	modules := func(want ...string) {
		t.Helper()
		if got := srv.userModules(alice.ID); !slices.Equal(got, want) {
			t.Fatal(got)
		}
		if got := fmt.Sprint(request("GET", "/api/me", "", 200)["modules"]); got != fmt.Sprint(want) {
			t.Fatal(got)
		}
	}
	modules("music", "video")
	request("POST", "/api/video/history", `[{"movie":{"title":"Film"},"watched_at":"2025-01-01T10:00:00Z"}]`, 201)
	request("PUT", "/api/settings", `{"public":"1","video_public":"1"}`, 200)
	for _, bad := range []string{"", "books", "music,"} {
		request("PUT", "/api/settings", `{"modules":"`+bad+`"}`, 400)
	}

	request("PUT", "/api/settings", `{"modules":"video"}`, 200)
	modules("video")
	me := request("GET", "/api/me", "", 200)
	if me["home_module"] != "video" || me["journal"] != false || me["public"] != false {
		t.Fatal(me)
	}
	if !srv.video.Public(alice.ID) {
		t.Fatal("hiding music stopped sharing videos")
	}
	if got := srv.userModules(1); len(got) != 2 {
		t.Fatal("changed another account", got)
	}
	if got := request("GET", "/api/diary?period=all", "", 200); len(got["events"].([]any)) != 1 {
		t.Fatal(got)
	}
	request("GET", "/api/diary?period=all&module=music", "", 404)
	if got := request("GET", "/api/diary/days?period=all", "", 200); len(got["days"].([]any)) != 1 {
		t.Fatal(got)
	}

	// An administrator can choose for others. Entries are still there.
	request("PUT", fmt.Sprintf("/api/users/%d", alice.ID), `{"modules":"music"}`, 200)
	modules("music")
	if srv.video.Public(alice.ID) {
		t.Fatal("a hidden diary is still shared")
	}
	request("PUT", "/api/users/99", `{"modules":"music"}`, 404)
	request("PUT", "/api/settings", `{"modules":"music,video"}`, 200)
	modules("music", "video")
	if got := request("GET", "/api/diary?period=all", "", 200); len(got["events"].([]any)) != 2 {
		t.Fatal(got)
	}

	// A server that no longer runs the only module in use falls back.
	request("PUT", "/api/settings", `{"modules":"video"}`, 200)
	srv.modules = []string{"music"}
	if got := srv.userModules(alice.ID); !slices.Equal(got, []string{"music"}) {
		t.Fatal(got)
	}
}
