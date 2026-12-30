// Startet ein Programm unter dem Systemaufruf-Filter, den Android jeder App auferlegt.
// Android im Container läuft ohne SELinux und lässt den Filter deshalb weg.

#include <dlfcn.h>
#include <stdio.h>
#include <sys/prctl.h>
#include <unistd.h>

int main(int argc, char **argv) {
    if (argc < 2) return 2;
    void *policy = dlopen("libseccomp_policy.so", RTLD_NOW);
    if (policy == NULL) {
        fprintf(stderr, "%s\n", dlerror());
        return 3;
    }
    // bool set_app_seccomp_filter()
    _Bool (*set_filter)(void) = (_Bool (*)(void)) dlsym(policy, "_Z22set_app_seccomp_filterv");
    if (set_filter == NULL) {
        fprintf(stderr, "%s\n", dlerror());
        return 4;
    }
    if (prctl(PR_SET_NO_NEW_PRIVS, 1, 0, 0, 0) != 0 || !set_filter()) return 5;
    execv(argv[1], argv + 1);
    perror(argv[1]);
    return 6;
}
