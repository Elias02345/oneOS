// Startet ein Programm unter dem Systemaufruf-Filter, den Android jeder App auferlegt.
//
// Android im Container läuft ohne SELinux, und Zygote lässt den Filter dann weg. Er steckt als Tabelle
// in libandroid_runtime.so. Dieses Programm liest ihn dort aus, damit er genau zur Android-Version passt.

#include <errno.h>
#include <fcntl.h>
#include <linux/audit.h>
#include <linux/filter.h>
#include <linux/seccomp.h>
#include <stddef.h>
#include <stdio.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/prctl.h>
#include <sys/stat.h>
#include <unistd.h>

#define LIBRARY "/system/lib64/libandroid_runtime.so"
#define MIN_LENGTH 40
#define MAX_LENGTH 500

static int is_allow(const struct sock_filter *rule) {
    return rule->code == (BPF_RET | BPF_K) && rule->k == SECCOMP_RET_ALLOW;
}

static int is_jump(const struct sock_filter *rule) {
    int is_known = rule->code == (BPF_JMP | BPF_JGE | BPF_K) || rule->code == (BPF_JMP | BPF_JEQ | BPF_K) || rule->code == (BPF_JMP | BPF_JA);
    return is_known && rule->k < 1000;
}

// Der erste Filter in der Bibliothek ist der für Apps, danach folgen App-Zygote und System.
static size_t find_filter(const char *data, size_t size, const struct sock_filter **start) {
    for (size_t offset = 0; offset + sizeof(struct sock_filter) <= size; offset += 4) {
        const struct sock_filter *rules = (const struct sock_filter *) (data + offset);
        size_t limit = (size - offset) / sizeof(struct sock_filter);
        size_t length = 0;
        while (length < limit && length < MAX_LENGTH && is_jump(rules + length)) length++;
        if (length >= MIN_LENGTH && length < limit && is_allow(rules + length)) {
            *start = rules;
            return length + 1;
        }
    }
    return 0;
}

int main(int argc, char **argv) {
    if (argc < 2) return 2;
    int file = open(LIBRARY, O_RDONLY | O_CLOEXEC);
    struct stat info;
    if (file < 0 || fstat(file, &info) != 0) return perror(LIBRARY), 3;
    const char *data = mmap(NULL, info.st_size, PROT_READ, MAP_PRIVATE, file, 0);
    if (data == MAP_FAILED) return perror("mmap"), 3;

    const struct sock_filter *rules = NULL;
    size_t count = find_filter(data, info.st_size, &rules);
    if (count == 0) return fprintf(stderr, "Kein Filter in %s\n", LIBRARY), 4;

    struct sock_filter program[MAX_LENGTH + 8];
    size_t length = 0;
    program[length++] = (struct sock_filter) BPF_STMT(BPF_LD | BPF_W | BPF_ABS, offsetof(struct seccomp_data, arch));
    program[length++] = (struct sock_filter) BPF_JUMP(BPF_JMP | BPF_JEQ | BPF_K, AUDIT_ARCH_AARCH64, 1, 0);
    program[length++] = (struct sock_filter) BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_TRAP);
    program[length++] = (struct sock_filter) BPF_STMT(BPF_LD | BPF_W | BPF_ABS, offsetof(struct seccomp_data, nr));
    memcpy(program + length, rules, count * sizeof(struct sock_filter));
    length += count;
    program[length++] = (struct sock_filter) BPF_STMT(BPF_RET | BPF_K, SECCOMP_RET_TRAP);

    struct sock_fprog filter = {.len = (unsigned short) length, .filter = program};
    if (prctl(PR_SET_NO_NEW_PRIVS, 1, 0, 0, 0) != 0) return perror("no_new_privs"), 5;
    if (prctl(PR_SET_SECCOMP, SECCOMP_MODE_FILTER, &filter) != 0) return perror("seccomp"), 5;
    execv(argv[1], argv + 1);
    perror(argv[1]);
    return 6;
}
