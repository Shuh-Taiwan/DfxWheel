/*
 * DfxPlay porting shim (new code, AGPL-3.0).
 *
 * The upstream FxSound dsp/ module declares a small set of helper
 * functions (Windows registry access in reg.h, wide-char file helpers
 * in File.h, mthIsLong_Wide in mth.h) whose implementations live
 * outside dsp/ in the Windows application and are not part of the
 * DSP engine. This file provides Android/Linux equivalents:
 *
 *  - Registry: an in-process key/value map. The engine uses the
 *    registry as a settings store (EQ band values, EQ on/off); an
 *    in-memory map preserves the read-back-what-you-wrote behaviour
 *    the engine's update logic relies on, without persisting
 *    anything. DfxPlay persists user settings itself via
 *    SharedPreferences and reapplies them at startup.
 *  - File helpers: narrow-conversion wrappers around fopen/access/
 *    mkdir, enough for the preset-file code paths.
 *  - mthIsLong_Wide: checks whether a wide string is an integer.
 */
#include <map>
#include <mutex>
#include <string>
#include <sys/stat.h>
#include <cstdio>
#include <cstdlib>
#include <unistd.h>

#include "codedefs.h"
#include "reg.h"
#include "File.h"
#include "mth.h"

namespace {

std::map<std::wstring, std::wstring> &registryMap()
{
    static std::map<std::wstring, std::wstring> map;
    return map;
}

std::mutex &registryMutex()
{
    static std::mutex mutex;
    return mutex;
}

std::wstring registryKey(int root, const wchar_t *path)
{
    std::wstring key = std::to_wstring(root);
    key += L"|";
    if (path != NULL)
        key += path;
    return key;
}

bool wideToNarrow(const wchar_t *wide, char *narrow, size_t narrow_size)
{
    if (wide == NULL)
        return false;
    return wcstombs(narrow, wide, narrow_size) != (size_t)-1;
}

} // namespace

int regCreateKey_Wide(int root, wchar_t *path, wchar_t *value)
{
    std::lock_guard<std::mutex> lock(registryMutex());
    registryMap()[registryKey(root, path)] = (value != NULL) ? value : L"";
    return OKAY;
}

int regCreateKey(int root, char *path, char *value)
{
    wchar_t wide_path[1024];
    wchar_t wide_value[1024];
    if (mbstowcs(wide_path, path, 1024) == (size_t)-1)
        return NOT_OKAY;
    if (mbstowcs(wide_value, value, 1024) == (size_t)-1)
        return NOT_OKAY;
    return regCreateKey_Wide(root, wide_path, wide_value);
}

int regReadKey_Wide(int root, wchar_t *path, int *key_exists, wchar_t *value,
                    unsigned long value_buffer_len)
{
    std::lock_guard<std::mutex> lock(registryMutex());
    auto it = registryMap().find(registryKey(root, path));
    if (it == registryMap().end()) {
        if (key_exists != NULL)
            *key_exists = IS_FALSE;
        if (value != NULL && value_buffer_len > 0)
            value[0] = L'\0';
        return OKAY;
    }
    if (key_exists != NULL)
        *key_exists = IS_TRUE;
    if (value != NULL && value_buffer_len > 0)
        wcsncpy(value, it->second.c_str(), value_buffer_len - 1),
            value[value_buffer_len - 1] = L'\0';
    return OKAY;
}

int regReadKey(int root, char *path, int *key_exists, char *value,
               unsigned long value_buffer_len)
{
    wchar_t wide_path[1024];
    wchar_t wide_value[1024];
    if (mbstowcs(wide_path, path, 1024) == (size_t)-1)
        return NOT_OKAY;
    int result = regReadKey_Wide(root, wide_path, key_exists, wide_value, 1024);
    if (result == OKAY && value != NULL && value_buffer_len > 0) {
        wcstombs(value, wide_value, value_buffer_len);
        value[value_buffer_len - 1] = '\0';
    }
    return result;
}

int regRemoveKey_Wide(int root, wchar_t *path)
{
    std::lock_guard<std::mutex> lock(registryMutex());
    registryMap().erase(registryKey(root, path));
    return OKAY;
}

int regRemoveKey(int root, char *path)
{
    wchar_t wide_path[1024];
    if (mbstowcs(wide_path, path, 1024) == (size_t)-1)
        return NOT_OKAY;
    return regRemoveKey_Wide(root, wide_path);
}

FILE *fileOpen_Wide(wchar_t *path, wchar_t *mode, CSlout * /*slout*/)
{
    char narrow_path[1024];
    char narrow_mode[16];
    if (!wideToNarrow(path, narrow_path, sizeof(narrow_path)))
        return NULL;
    if (!wideToNarrow(mode, narrow_mode, sizeof(narrow_mode)))
        return NULL;
    return fopen(narrow_path, narrow_mode);
}

int fileExist_Wide(wchar_t *path, int *exists)
{
    char narrow_path[1024];
    if (exists == NULL)
        return NOT_OKAY;
    *exists = IS_FALSE;
    if (!wideToNarrow(path, narrow_path, sizeof(narrow_path)))
        return OKAY;
    if (access(narrow_path, F_OK) == 0)
        *exists = IS_TRUE;
    return OKAY;
}

int fileCreateDirectoryAndParents_Wide(wchar_t *path, int *created, CSlout * /*slout*/)
{
    char narrow_path[1024];
    if (created != NULL)
        *created = IS_FALSE;
    if (!wideToNarrow(path, narrow_path, sizeof(narrow_path)))
        return NOT_OKAY;
    /* Create each path component in turn (POSIX paths only). */
    for (char *p = narrow_path + 1; *p != '\0'; p++) {
        if (*p == '/') {
            *p = '\0';
            mkdir(narrow_path, 0777);
            *p = '/';
        }
    }
    if (mkdir(narrow_path, 0777) == 0 && created != NULL)
        *created = IS_TRUE;
    return OKAY;
}

int mthIsLong_Wide(wchar_t *str, int *is_long)
{
    if (str == NULL || is_long == NULL)
        return NOT_OKAY;
    wchar_t *end = NULL;
    wcstol(str, &end, 10);
    *is_long = (end != str && end != NULL && *end == L'\0') ? IS_TRUE : IS_FALSE;
    return OKAY;
}

/* CSlout: upstream implementation lives outside dsp/ (Windows app).
 * DfxPlay passes a NULL slout to the engine; these no-op methods only
 * exist so the dsp/ translation units link. */
#include "slout.h"
#include "u_DfxDsp.h"

CSlout::CSlout(void) : m_linenum(0) { m_msg[0] = '\0'; m_wcp_msg[0] = L'\0'; }
int CSlout::Display(int, char *) { return 0; }
int CSlout::Message(int, char *) { return 0; }
int CSlout::Error(int, char *) { return 0; }
int CSlout::Warning(int, char *) { return 0; }
int CSlout::Display_Wide(int, wchar_t *) { return 0; }
int CSlout::Message_Wide(int, wchar_t *) { return 0; }
int CSlout::Error_Wide(int, wchar_t *) { return 0; }
int CSlout::Warning_Wide(int, wchar_t *) { return 0; }
int sloutDisplayFileAndLine(char *, long) { return 0; }

int CDerivedSlout1::Display(int, char *) { return 0; }
int CDerivedSlout1::Error(int, char *) { return 0; }
int CDerivedSlout1::Display_Wide(int, wchar_t *) { return 0; }
int CDerivedSlout1::Error_Wide(int, wchar_t *) { return 0; }
