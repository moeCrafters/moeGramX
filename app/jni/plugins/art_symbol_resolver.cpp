#include <elf.h>
#include <inttypes.h>
#include <fcntl.h>
#include <link.h>
#include <stddef.h>
#include <stdint.h>
#include <string.h>
#include <stdlib.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

#include <android/log.h>
#include <string_view>

#define TAG "mgx-native"

extern "C" {

struct ElfView {
  const void *base = nullptr; // mmap of the file
  size_t size = 0;
  ElfW(Ehdr) *ehdr = nullptr;
  ElfW(Shdr) *shdrs = nullptr;
  const char *shstrtab = nullptr;
  ElfW(Sym) *symtab = nullptr;
  ElfW(Word) symcount = 0;
  const char *strtab = nullptr;
  ElfW(Word) strsize = 0;
  uintptr_t load_bias = 0;
  // === .gnu_debugdata mini-elf === //
  void *mini_base = nullptr;
  size_t mini_size = 0;
  ElfW(Sym) *mini_symtab = nullptr;
  ElfW(Word) mini_symcount = 0;
  const char *mini_strtab = nullptr;
  ElfW(Word) mini_strsize = 0;
  size_t debug_offset = 0, debug_size = 0;
};

static ElfView g_view;
static int g_misses = 0;

static void *mgx_art_thread_self () {
#if defined(__aarch64__)
  uintptr_t tp;
  __asm__ volatile ("mrs %0, tpidr_el0" : "=r" (tp));
  return ((void **) tp)[7];
#elif defined(__arm__)
  uintptr_t tp;
  __asm__ volatile ("mrc p15, 0, %0, c13, c0, 3" : "=r" (tp));
  return ((void **) tp)[7];
#elif defined(__x86_64__)
  uintptr_t tp;
  __asm__ volatile ("movq %%fs:0, %0" : "=r" (tp));
  return ((void **) tp)[7];
#elif defined(__i386__)
  uintptr_t tp;
  __asm__ volatile ("movl %%gs:0, %0" : "=r" (tp));
  return ((void **) tp)[7];
#else
  return nullptr;
#endif
}

static bool elf_view_init ();

static bool parse_elf_symtab (const void *base, size_t size,
    ElfW(Sym) **out_symtab, ElfW(Word) *out_symcount, const char **out_strtab, ElfW(Word) *out_strsize) {
  auto *ehdr = (ElfW(Ehdr) *) base;
  if (size < sizeof(ElfW(Ehdr)) || memcmp(ehdr->e_ident, ELFMAG, SELFMAG) != 0) {
    __android_log_print(ANDROID_LOG_ERROR, TAG, "mini-elf: not an ELF file (size=%zu)", size);
    return false;
  }
  auto *shdrs = (ElfW(Shdr) *) ((char *) base + ehdr->e_shoff);
  if (ehdr->e_shoff == 0 || (char *) shdrs + ehdr->e_shentsize * 1 > (char *) base + size) {
    __android_log_print(ANDROID_LOG_ERROR, TAG, "mini-elf: no section headers");
    return false;
  }
  unsigned shnum = ehdr->e_shnum != 0 ? ehdr->e_shnum : (unsigned) shdrs[0].sh_size;
  if (shnum == 0) {
    __android_log_print(ANDROID_LOG_ERROR, TAG, "mini-elf: zero sections");
    return false;
  }
  for (unsigned i = 0; i < shnum; i++) {
    ElfW(Shdr) &sh = shdrs[i];
    if (sh.sh_type == SHT_SYMTAB && sh.sh_link < shnum) {
      *out_symtab = (ElfW(Sym) *) ((char *) base + sh.sh_offset);
      *out_symcount = sh.sh_size / sizeof(ElfW(Sym));
      *out_strtab = (const char *) base + shdrs[sh.sh_link].sh_offset;
      *out_strsize = shdrs[sh.sh_link].sh_size;
      return true;
    }
  }
  __android_log_print(ANDROID_LOG_ERROR, TAG, "mini-elf: no SHT_SYMTAB found");
  return false;
}

static void *find_art_symbol_internal (const char *name, size_t len, bool exact) {
  if (!elf_view_init()) {
    return nullptr;
  }
  struct SymView {
    ElfW(Sym) *symtab;
    ElfW(Word) symcount;
    const char *strtab;
    ElfW(Word) strsize;
  };
  const SymView views[] = {
    { g_view.mini_symtab, g_view.mini_base ? g_view.mini_symcount : 0,
      g_view.mini_strtab, g_view.mini_base ? g_view.mini_strsize : 0 },
    { g_view.symtab, g_view.symcount, g_view.strtab, g_view.strsize },
  };
  for (const auto &view : views) {
    for (ElfW(Word) i = 0; view.symtab && i < view.symcount; i++) {
      const ElfW(Sym) &sym = view.symtab[i];
      if (sym.st_name >= view.strsize || sym.st_shndx == SHN_UNDEF) {
        continue;
      }
      const char *symname = view.strtab + sym.st_name;
      if (strncmp(symname, name, len) == 0 && (!exact || symname[len] == 0)) {
        return (void *) (g_view.load_bias + sym.st_value);
      }
    }
  }
  // lsplant init fails when its needed libart symbols cannot be resolved
  // log the first few misses so failures are diagnosable in logcat
  if (++g_misses <= 20) {
    __android_log_print(ANDROID_LOG_WARN, TAG, "libart symbol not found (%s): %.*s",
      exact ? "exact" : "prefix", (int) len, name);
    if (exact) {
    int shown = 0;
    const SymView diagViews[] = {
      { g_view.mini_symtab, g_view.mini_base ? g_view.mini_symcount : 0,
        g_view.mini_strtab, g_view.mini_base ? g_view.mini_strsize : 0 },
      { g_view.symtab, g_view.symcount, g_view.strtab, g_view.strsize },
    };
    if (len > 6) {
      for (const auto &view : diagViews) {
        for (ElfW(Word) i = 1; view.symtab && i < view.symcount && shown < 5; i++) {
          if (view.symtab[i].st_name < view.strsize && view.symtab[i].st_shndx != SHN_UNDEF) {
            const char *n = view.strtab + view.symtab[i].st_name;
            if (strstr(n, name) != nullptr) {
              __android_log_print(ANDROID_LOG_WARN, TAG, "  close match: %s", n);
              shown++;
            }
          }
        }
      }
      if (shown == 0) {
        for (const auto &view : diagViews) {
          for (ElfW(Word) i = 1; view.symtab && i < view.symcount && shown < 5; i++) {
            if (view.symtab[i].st_name < view.strsize && view.symtab[i].st_shndx != SHN_UNDEF) {
              const char *n = view.strtab + view.symtab[i].st_name;
              if (strncmp(n, name, 8) == 0) {
                __android_log_print(ANDROID_LOG_WARN, TAG, "  related symbol: %s", n);
                shown++;
              }
            }
          }
        }
      }
    }
    }
    static const char kCurrentFromGdb[] = "_ZN3art6Thread14CurrentFromGdbEv";
    if (len == sizeof(kCurrentFromGdb) - 1 && strncmp(name, kCurrentFromGdb, len) == 0) {
      __android_log_print(ANDROID_LOG_WARN, TAG,
        "providing TLS stub for Thread::CurrentFromGdb (libart symtab lacks it)");
      return (void *) &mgx_art_thread_self;
    }
  }
  return nullptr;
}

static bool elf_view_init () {
  if (g_view.base) {
    return true;
  }
  FILE *maps = fopen("/proc/self/maps", "r");
  if (!maps) {
    return false;
  }
  char line[1024];
  char path[900] = {0};
  uintptr_t best_start = 0, best_offset = 0;
  bool have_mapping = false;
  while (fgets(line, sizeof(line), maps)) {
    if (strstr(line, "libart.so")) {
      // "7f...-7f... r-xp 0001a000 fd:01 123 /apex/com.android.art/lib64/libart.so"
      uintptr_t start, end, offset;
      char perms[8];
      if (sscanf(line, "%" SCNxPTR "-%" SCNxPTR " %7s %" SCNxPTR, &start, &end, perms, &offset) == 4) {
        if (!have_mapping || start < best_start) {
          have_mapping = true;
          best_start = start;
          best_offset = offset;
        }
        char *p = strchr(line, '/');
        if (p) {
          char *nl = strchr(p, '\n');
          if (nl) {
            *nl = 0;
          }
          snprintf(path, sizeof(path), "%s", p);
        }
      }
    }
  }
  fclose(maps);
  if (!path[0] || !have_mapping) {
    __android_log_print(ANDROID_LOG_ERROR, TAG, "libart.so not found in /proc/self/maps");
    return false;
  }
  g_view.load_bias = best_start - best_offset;
  int fd = open(path, O_RDONLY | O_CLOEXEC);  if (fd < 0) {
    __android_log_print(ANDROID_LOG_ERROR, TAG, "failed to open %s", path);
    return false;
  }
  struct stat st;
  if (fstat(fd, &st) != 0 || st.st_size <= 0) {
    close(fd);
    __android_log_print(ANDROID_LOG_ERROR, TAG, "fstat failed for %s", path);
    return false;
  }
  void *base = mmap(nullptr, (size_t) st.st_size, PROT_READ, MAP_PRIVATE, fd, 0);
  close(fd);
  if (base == MAP_FAILED) {
    __android_log_print(ANDROID_LOG_ERROR, TAG, "mmap failed for %s", path);
    return false;
  }
  auto *ehdr = (ElfW(Ehdr) *) base;
  if (memcmp(ehdr->e_ident, ELFMAG, SELFMAG) != 0) {
    munmap(base, (size_t) st.st_size);
    __android_log_print(ANDROID_LOG_ERROR, TAG, "%s is not an ELF file", path);
    return false;
  }
  g_view.base = base;  g_view.size = (size_t) st.st_size;
  g_view.ehdr = ehdr;
  ElfW(Shdr) &sh0 = ((ElfW(Shdr) *) ((char *) base + ehdr->e_shoff))[0];
  unsigned shnum = ehdr->e_shnum != 0 ? ehdr->e_shnum : (unsigned) sh0.sh_size;
  g_view.shdrs = (ElfW(Shdr) *) ((char *) base + ehdr->e_shoff);
  g_view.shstrtab = (const char *) base + g_view.shdrs[ehdr->e_shstrndx].sh_offset;
  unsigned strtab_index = 0;
  for (unsigned i = 0; i < shnum; i++) {
    ElfW(Shdr) &sh = g_view.shdrs[i];
    const char *name = g_view.shstrtab + sh.sh_name;
    if ((sh.sh_type == SHT_SYMTAB) || (sh.sh_type == SHT_DYNSYM && g_view.symtab == nullptr)) {
      g_view.symtab = (ElfW(Sym) *) ((char *) base + sh.sh_offset);
      g_view.symcount = sh.sh_size / sizeof(ElfW(Sym));
      strtab_index = sh.sh_link;
      if (sh.sh_type == SHT_SYMTAB) {
        break;
      }
    }
    if (strcmp(name, ".gnu_debugdata") == 0) {
      g_view.debug_offset = sh.sh_offset;
      g_view.debug_size = sh.sh_size;
    }
  }
  if (g_view.symtab != nullptr) {
    ElfW(Shdr) &strsh = g_view.shdrs[strtab_index];    g_view.strtab = (const char *) base + strsh.sh_offset;
    g_view.strsize = strsh.sh_size;
  }
  __android_log_print(ANDROID_LOG_INFO, TAG, "libart symtab: %u symbols", g_view.symcount);
  return g_view.symtab != nullptr;
}

void *mgx_find_art_symbol (const char *name, size_t len) {
  return find_art_symbol_internal(name, len, true);
}

void *mgx_find_art_symbol_prefix (const char *prefix, size_t len) {
  return find_art_symbol_internal(prefix, len, false);
}

bool mgx_elf_view_init () {
  return elf_view_init();
}

bool mgx_get_debugdata (const void **data, size_t *size) {
  if (!elf_view_init() || g_view.debug_size == 0) {
    return false;
  }
  *data = (const char *) g_view.base + g_view.debug_offset;
  *size = g_view.debug_size;
  return true;
}

bool mgx_set_mini_elf (const void *data, size_t size) {
  free(g_view.mini_base);
  g_view.mini_base = nullptr;
  g_view.mini_size = 0;
  void *copy = malloc(size);
  if (!copy) {
    return false;
  }
  memcpy(copy, data, size);
  ElfW(Sym) *symtab = nullptr;
  ElfW(Word) symcount = 0;
  const char *strtab = nullptr;
  ElfW(Word) strsize = 0;
  if (!parse_elf_symtab(copy, size, &symtab, &symcount, &strtab, &strsize)) {
    free(copy);
    return false;
  }
  g_view.mini_base = copy;
  g_view.mini_size = size;
  g_view.mini_symtab = symtab;
  g_view.mini_symcount = symcount;
  g_view.mini_strtab = strtab;
  g_view.mini_strsize = strsize;
  __android_log_print(ANDROID_LOG_INFO, TAG, "mini-elf symtab: %u symbols", symcount);
  return true;
}

} // extern "C"
