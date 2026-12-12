#if defined(_WIN32) && !defined(__MINGW32__)
#include <stddef.h>
typedef unsigned short mode_t;
typedef ptrdiff_t ssize_t;
#endif

#include <git2.h>
#include <git2/sys/alloc.h>
#include <git2/sys/commit.h>
#include <git2/sys/commit_graph.h>
#include <git2/sys/config.h>
#include <git2/sys/cred.h>
#include <git2/sys/credential.h>
#include <git2/sys/diff.h>
#include <git2/sys/email.h>
#include <git2/sys/errors.h>
#include <git2/sys/filter.h>
#include <git2/sys/hashsig.h>
#include <git2/sys/index.h>
#include <git2/sys/mempack.h>
#include <git2/sys/merge.h>
#include <git2/sys/midx.h>
#include <git2/sys/odb_backend.h>
#include <git2/sys/openssl.h>
#include <git2/sys/path.h>
#include <git2/sys/refdb_backend.h>
#include <git2/sys/refs.h>
#include <git2/sys/remote.h>
#include <git2/sys/repository.h>
#include <git2/sys/stream.h>
#include <git2/sys/transport.h>

GIT_EXTERN(int) git_config_unlock(git_config *config, void *data, int commit);

/* libssh2.h's layouts, which src/build/libssh2-check/check.c holds the built libssh2 to */
struct _LIBSSH2_USERAUTH_KBDINT_PROMPT {
	unsigned char *text;
	size_t length;
	unsigned char echo;
};

struct _LIBSSH2_USERAUTH_KBDINT_RESPONSE {
	char *text;
	unsigned int length;
};
