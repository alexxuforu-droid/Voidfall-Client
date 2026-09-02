//go:build windows

package main

import (
	"os"
	"os/exec"
	"reflect"
	"syscall"
	"unsafe"
)

const createNoWindow = 0x08000000

func setNoWindow(cmd *exec.Cmd) {
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: createNoWindow}
}

// Kill-on-close Job Object: the game JVM must die with the launcher, even
// when the launcher itself is force-killed or crashes (fault scenario 5 -
// an orphaned Minecraft after launcher death is a process-tree leak).
var (
	k32                         = syscall.NewLazyDLL("kernel32.dll")
	procCreateJobObjectW        = k32.NewProc("CreateJobObjectW")
	procSetInformationJobObject = k32.NewProc("SetInformationJobObject")
	procAssignProcessToJobObject = k32.NewProc("AssignProcessToJobObject")
	procIsProcessInJob          = k32.NewProc("IsProcessInJob")
)

type ioCounters struct {
	ReadOperationCount, WriteOperationCount, OtherOperationCount,
	ReadTransferCount, WriteTransferCount, OtherTransferCount uint64
}

type jobBasicLimits struct {
	PerProcessUserTimeLimit int64
	PerJobUserTimeLimit     int64
	LimitFlags              uint32
	MinimumWorkingSetSize   uintptr
	MaximumWorkingSetSize   uintptr
	ActiveProcessLimit      uint32
	Affinity                uintptr
	PriorityClass           uint32
	SchedulingClass         uint32
}

type jobExtendedLimits struct {
	Basic              jobBasicLimits
	Io                 ioCounters
	ProcessMemoryLimit uintptr
	JobMemoryLimit     uintptr
	PeakProcessMemoryUsed uintptr
	PeakJobMemoryUsed  uintptr
}

const (
	jobObjectExtendedLimitInformation = 9
	jobObjectLimitKillOnJobClose      = 0x2000
)

var gameJob uintptr

// ensureGameJob creates the kill-on-close job exactly once and FAILS LOUDLY
// if SetInformationJobObject errors - a job without the kill flag is the
// exact silent failure that left an orphaned game behind.
func ensureGameJob() (uintptr, string) {
	if gameJob != 0 {
		return gameJob, ""
	}
	h, _, err := procCreateJobObjectW.Call(0, 0)
	if h == 0 {
		return 0, "CreateJobObjectW: " + err.Error()
	}
	info := jobExtendedLimits{}
	info.Basic.LimitFlags = jobObjectLimitKillOnJobClose
	r, _, err := procSetInformationJobObject.Call(
		h,
		jobObjectExtendedLimitInformation,
		uintptr(unsafe.Pointer(&info)),
		unsafe.Sizeof(info),
	)
	if r == 0 {
		return 0, "SetInformationJobObject(KILL_ON_JOB_CLOSE): " + err.Error()
	}
	gameJob = h
	return gameJob, ""
}

// attachGameJobCmd puts the just-started game process into the kill-on-close
// job. OpenProcess(PID) returned "Access is denied" on this system (EDR/
// security policy - proven by the jobtest probe), so we recover the handle
// Go already owns from os.Process's unexported field via reflection. If the
// stdlib layout ever changes this fails LOUD, never silently. Returns "" on
// success.
func attachGameJobCmd(cmd *exec.Cmd) string {
	job, msg := ensureGameJob()
	if msg != "" {
		return msg
	}
	if cmd.Process == nil {
		return "no process"
	}
	ph := reflectProcessHandle(cmd.Process)
	if ph == 0 {
		return "could not recover process handle"
	}
	r, _, err := procAssignProcessToJobObject.Call(job, ph)
	if r == 0 {
		return "AssignProcessToJobObject: " + err.Error()
	}
	// verify membership - a silent non-assign is worse than a loud error
	var inJob int32
	rv, _, _ := procIsProcessInJob.Call(ph, 0, uintptr(unsafe.Pointer(&inJob)))
	if rv == 0 || inJob == 0 {
		return "job attach not effective (IsProcessInJob=0)"
	}
	return ""
}

// reflectProcessHandle digs the Win32 HANDLE out of os.Process, which (Go
// 1.24+) stores it inside an unexported *os.processHandle wrapper.
func reflectProcessHandle(p *os.Process) uintptr {
	v := reflect.Indirect(reflect.ValueOf(p))
	ph := v.FieldByName("handle")
	if !ph.IsValid() || ph.Kind() != reflect.Ptr {
		if ph.IsValid() && ph.Kind() == reflect.Uintptr {
			return uintptr(ph.Uint())
		}
		return 0
	}
	inner := reflect.Indirect(ph)
	h := inner.FieldByName("handle")
	if !h.IsValid() || h.Kind() != reflect.Uintptr {
		return 0
	}
	return uintptr(h.Uint())
}
