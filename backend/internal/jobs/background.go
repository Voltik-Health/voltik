package jobs

import (
	"fmt"
	"log/slog"
	"sync"
)

// Background runs the short tasks that a request starts and does not wait
// for, such as the push that tells someone about a change. A panic is logged
// and ends only its own task. The tasks use the database, so at shutdown the
// API waits for them before it closes the pool.
type Background struct {
	log   *slog.Logger
	tasks sync.WaitGroup
}

func NewBackground(log *slog.Logger) *Background { return &Background{log: log} }

// Go runs the task in its own goroutine.
func (b *Background) Go(name string, task func()) {
	b.tasks.Add(1)
	go func() {
		defer b.tasks.Done()
		defer func() {
			if v := recover(); v != nil {
				b.log.Error("background task panicked", "task", name, "panic", fmt.Sprint(v))
			}
		}()
		task()
	}()
}

// Wait returns when no task is running. The API calls it once the server has
// stopped taking requests.
func (b *Background) Wait() { b.tasks.Wait() }
