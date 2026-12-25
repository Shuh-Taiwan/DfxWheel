/*
 * DfxPlay porting shim (new code, AGPL-3.0).
 *
 * Minimal stand-in for <windows.h> so the upstream FxSound DfxDsp
 * sources (which include windows.h in many translation units) can be
 * compiled for Android/Linux. Only the types and functions actually
 * referenced by the dsp/ module are provided. Message boxes become
 * no-ops; there is no GUI to show them on.
 */
#ifndef DFXPLAY_SHIM_WINDOWS_H
#define DFXPLAY_SHIM_WINDOWS_H

#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include <time.h>
#include <unistd.h>
#include <wchar.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef unsigned char BYTE;
typedef unsigned short WORD;
#define DWORD unsigned int
typedef int BOOL;
typedef void *HANDLE;
#define HWND void *
typedef void *LPVOID;
typedef unsigned int UINT;
typedef long LONG;
#define WAVE_FORMAT_PCM 1
#define WAVE_FORMAT_QUERY 0x0001
#define MMSYSERR_NOERROR 0
#define CALLBACK_NULL 0
#define MMIO_CREATERIFF 0x0020
#define GMEM_MOVEABLE 0x0002
#define GMEM_SHARE 0x2000
#define GMEM_ZEROINIT 0x0040
typedef unsigned long WPARAM;
typedef long LPARAM;
typedef unsigned long DWORD_PTR;
typedef void *HINSTANCE;
typedef char *HPSTR;
typedef void *HWAVEIN;
typedef void *HWAVEOUT;
typedef HWAVEOUT *LPHWAVEOUT;
typedef HWAVEIN *LPHWAVEIN;

typedef struct wavehdr_tag {
    char *lpData;
    DWORD dwBufferLength;
    DWORD dwBytesRecorded;
    DWORD_PTR dwUser;
    DWORD dwFlags;
    DWORD dwLoops;
    struct wavehdr_tag *lpNext;
    DWORD_PTR reserved;
} WAVEHDR;
typedef WAVEHDR *LPWAVEHDR;

/* Legacy Windows multimedia (mmio / waveOut) types used by the
 * upstream PWAV utility. DfxPlay never calls these paths; the stubs
 * below only let the translation units compile and link. */
typedef void *HMMIO;
typedef unsigned int MMRESULT;
typedef struct mmckinfo_tag {
    DWORD ckid;
    DWORD cksize;
    DWORD fccType;
    DWORD dwDataOffset;
    DWORD dwFlags;
} MMCKINFO;
typedef MMCKINFO *LPMMCKINFO;
typedef struct waveformat_tag {
    WORD wFormatTag;
    WORD nChannels;
    DWORD nSamplesPerSec;
    DWORD nAvgBytesPerSec;
    WORD nBlockAlign;
    WORD wBitsPerSample;
    WORD cbSize;
} WAVEFORMATEX;
typedef WAVEFORMATEX *LPWAVEFORMATEX;

#define mmioFOURCC(ch0, ch1, ch2, ch3) \
    ((DWORD)(BYTE)(ch0) | ((DWORD)(BYTE)(ch1) << 8) | \
     ((DWORD)(BYTE)(ch2) << 16) | ((DWORD)(BYTE)(ch3) << 24))
#define MMIO_ALLOCBUF 0x00010000
#define LMEM_FIXED 0x0000
#define LMEM_MOVEABLE 0x0002
#define LMEM_ZEROINIT 0x0040
#define LOWORD(l) ((WORD)((DWORD_PTR)(l) & 0xffff))
#define HIWORD(l) ((WORD)(((DWORD_PTR)(l) >> 16) & 0xffff))

static inline HANDLE LocalAlloc(UINT flags, size_t bytes)
{
    if (flags & LMEM_ZEROINIT)
        return calloc(1, bytes);
    return malloc(bytes);
}
static inline HANDLE LocalFree(HANDLE h) { free(h); return NULL; }
static inline void *LocalLock(HANDLE h) { return h; }
static inline int LocalUnlock(HANDLE h) { (void)h; return 1; }
static inline HANDLE GlobalAlloc(UINT flags, size_t bytes)
{ return LocalAlloc(flags, bytes); }
static inline HANDLE GlobalFree(HANDLE h) { free(h); return NULL; }
static inline void *GlobalLock(HANDLE h) { return h; }
static inline int GlobalUnlock(HANDLE h) { (void)h; return 1; }

#define MMIO_READ 0x00000000
#define MMIO_WRITE 0x00000001
#define MMIO_CREATE 0x00001000
#define MMIO_FINDCHUNK 0x0010
#define MMIO_FINDRIFF 0x0020
#define WAVE_MAPPER ((unsigned int)-1)
#define CALLBACK_WINDOW 0x00010000
#define WHDR_DONE 0x00000001
#define WHDR_PREPARED 0x00000002

static inline HMMIO mmioOpenW(wchar_t *filename, void *info, DWORD flags)
{ (void)filename; (void)info; (void)flags; return NULL; }
static inline MMRESULT mmioClose(HMMIO h, UINT flags)
{ (void)h; (void)flags; return 1; }
static inline long mmioRead(HMMIO h, char *buf, long count)
{ (void)h; (void)buf; (void)count; return -1; }
static inline long mmioWrite(HMMIO h, const char *buf, long count)
{ (void)h; (void)buf; (void)count; return -1; }
static inline MMRESULT mmioDescend(HMMIO h, LPMMCKINFO ck, const MMCKINFO *parent, UINT flags)
{ (void)h; (void)ck; (void)parent; (void)flags; return 1; }
static inline MMRESULT mmioAscend(HMMIO h, LPMMCKINFO ck, UINT flags)
{ (void)h; (void)ck; (void)flags; return 1; }
static inline MMRESULT mmioCreateChunk(HMMIO h, LPMMCKINFO ck, UINT flags)
{ (void)h; (void)ck; (void)flags; return 1; }
static inline MMRESULT waveInOpen(HWAVEIN *h, unsigned int id, LPWAVEFORMATEX fmt,
                                  DWORD_PTR cb, DWORD_PTR inst, DWORD flags)
{ (void)h; (void)id; (void)fmt; (void)cb; (void)inst; (void)flags; return 1; }
static inline MMRESULT waveOutOpen(HWAVEOUT *h, unsigned int id, LPWAVEFORMATEX fmt,
                                   DWORD_PTR cb, DWORD_PTR inst, DWORD flags)
{ (void)h; (void)id; (void)fmt; (void)cb; (void)inst; (void)flags; return 1; }
static inline MMRESULT waveInPrepareHeader(HWAVEIN h, LPWAVEHDR hdr, UINT size)
{ (void)h; (void)hdr; (void)size; return 1; }
static inline MMRESULT waveOutPrepareHeader(HWAVEOUT h, LPWAVEHDR hdr, UINT size)
{ (void)h; (void)hdr; (void)size; return 1; }
static inline MMRESULT waveInUnprepareHeader(HWAVEIN h, LPWAVEHDR hdr, UINT size)
{ (void)h; (void)hdr; (void)size; return 1; }
static inline MMRESULT waveOutUnprepareHeader(HWAVEOUT h, LPWAVEHDR hdr, UINT size)
{ (void)h; (void)hdr; (void)size; return 1; }
static inline MMRESULT waveInAddBuffer(HWAVEIN h, LPWAVEHDR hdr, UINT size)
{ (void)h; (void)hdr; (void)size; return 1; }
static inline MMRESULT waveOutWrite(HWAVEOUT h, LPWAVEHDR hdr, UINT size)
{ (void)h; (void)hdr; (void)size; return 1; }
static inline MMRESULT waveInStart(HWAVEIN h) { (void)h; return 1; }
static inline MMRESULT waveInReset(HWAVEIN h) { (void)h; return 1; }
static inline MMRESULT waveOutReset(HWAVEOUT h) { (void)h; return 1; }
static inline MMRESULT waveOutPause(HWAVEOUT h) { (void)h; return 1; }
static inline MMRESULT waveOutRestart(HWAVEOUT h) { (void)h; return 1; }
static inline MMRESULT waveInClose(HWAVEIN h) { (void)h; return 1; }
static inline MMRESULT waveOutClose(HWAVEOUT h) { (void)h; return 1; }

static inline int FreeLibrary(HINSTANCE h) { (void)h; return 1; }
static inline HINSTANCE LoadLibrary(const char *name) { (void)name; return NULL; }
static inline void *GetProcAddress(HINSTANCE h, const char *name)
{ (void)h; (void)name; return NULL; }
typedef const char *LPCTSTR;
typedef const wchar_t *LPCWSTR;
typedef unsigned int UINT;
#define FAR
#ifndef TRUE
#define TRUE 1
#endif
#ifndef FALSE
#define FALSE 0
#endif
#define MB_OK 0

#define __int64 long long

typedef struct _LARGE_INTEGER {
    long long QuadPart;
} LARGE_INTEGER;

typedef struct _FILETIME {
    DWORD dwLowDateTime;
    DWORD dwHighDateTime;
} FILETIME;

typedef struct _SECURITY_ATTRIBUTES {
    DWORD nLength;
    LPVOID lpSecurityDescriptor;
    BOOL bInheritHandle;
} SECURITY_ATTRIBUTES;
typedef SECURITY_ATTRIBUTES *LPSECURITY_ATTRIBUTES;

static inline int MessageBoxA(void *hwnd, const char *text, const char *caption, unsigned int type)
{
    (void)hwnd; (void)text; (void)caption; (void)type;
    return 0;
}
static inline int MessageBoxW(void *hwnd, const wchar_t *text, const wchar_t *caption, unsigned int type)
{
    (void)hwnd; (void)text; (void)caption; (void)type;
    return 0;
}
#define MessageBox MessageBoxW

static inline void Sleep(unsigned int ms)
{
    usleep((useconds_t)ms * 1000);
}

static inline int QueryPerformanceCounter(LARGE_INTEGER *counter)
{
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    counter->QuadPart = (long long)ts.tv_sec * 1000000000LL + ts.tv_nsec;
    return 1;
}

static inline int _wtoi(const wchar_t *str)
{
    return (int)wcstol(str, NULL, 10);
}

static inline long _wtol(const wchar_t *str)
{
    return wcstol(str, NULL, 10);
}

static inline double _wtof(const wchar_t *str)
{
    return wcstod(str, NULL);
}

#define _stricmp strcasecmp
#define _wcsicmp wcscasecmp

/* MSVC secure fopen for wide paths; convert to narrow and use fopen. */
static inline int _wfopen_s(FILE **stream, const wchar_t *filename, const wchar_t *mode)
{
    char path[1024];
    char mode_narrow[16];
    if (stream == NULL || filename == NULL || mode == NULL)
        return 1;
    if (wcstombs(path, filename, sizeof(path)) == (size_t)-1)
        return 1;
    if (wcstombs(mode_narrow, mode, sizeof(mode_narrow)) == (size_t)-1)
        return 1;
    *stream = fopen(path, mode_narrow);
    return (*stream == NULL) ? 1 : 0;
}

#ifdef __cplusplus
}
#endif

#endif /* DFXPLAY_SHIM_WINDOWS_H */
