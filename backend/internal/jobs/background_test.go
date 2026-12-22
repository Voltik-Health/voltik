package jobs

import (
	"bytes"
	"log/slog"
	"strings"
	"testing"
	"time"
)

func TestBackground(t *testing.T) {
	var logs bytes.Buffer
	b := NewBackground(slog.New(slog.NewTextHandler(&logs, nil)))

	// A panic ends its own task, not the API nor the other tasks.
	b.Go("breaks", func() { panic("no such token") })
	release, finished := make(chan struct{}), false
	b.Go("slow", func() {
		<-release
		finished = true
	})

	waited := make(chan struct{})
	go func() {
		b.Wait()
		close(waited)
	}()
	select {
	case <-waited:
		t.Fatal("Wait returned while a task was running")
	case <-time.After(20 * time.Millisecond):
	}
	close(release)
	<-waited
	if !finished {
		t.Fatal("Wait returned before the task finished")
	}
	if !strings.Contains(logs.String(), "task=breaks") || !strings.Contains(logs.String(), "no such token") {
		t.Fatalf("the panic is logged: %q", logs.String())
	}
}
