#include <libssh2.h>
#include <stddef.h>
#include <stdio.h>
#include <string.h>

struct prompt { unsigned char *text; size_t length; unsigned char echo; };
struct response { char *text; unsigned int length; };

_Static_assert(sizeof(LIBSSH2_USERAUTH_KBDINT_PROMPT) == sizeof(struct prompt)
	&& offsetof(LIBSSH2_USERAUTH_KBDINT_PROMPT, length) == offsetof(struct prompt, length)
	&& offsetof(LIBSSH2_USERAUTH_KBDINT_PROMPT, echo) == offsetof(struct prompt, echo),
	"src/jextract/libgit2.h binds another LIBSSH2_USERAUTH_KBDINT_PROMPT than this libssh2 has");
_Static_assert(sizeof(LIBSSH2_USERAUTH_KBDINT_RESPONSE) == sizeof(struct response)
	&& offsetof(LIBSSH2_USERAUTH_KBDINT_RESPONSE, length) == offsetof(struct response, length),
	"src/jextract/libgit2.h binds another LIBSSH2_USERAUTH_KBDINT_RESPONSE than this libssh2 has");

static int has(const char **algs, int count, const char *name)
{
	for (int i = 0; i < count; i++) {
		if (strcmp(algs[i], name) == 0)
			return 1;
	}
	return 0;
}

int main(void)
{
	static const char *required[] = { "ssh-ed25519", "ecdsa-sha2-nistp256", "ecdsa-sha2-nistp384",
		"ecdsa-sha2-nistp521", "rsa-sha2-512", "rsa-sha2-256" };
	static const char *refused[] = { "ssh-rsa", "ssh-rsa-cert-v01@openssh.com", "ssh-dss" };
	const char **algs = NULL;
	int failed = 0;

	if (libssh2_init(0) != 0)
		return 2;
	LIBSSH2_SESSION *session = libssh2_session_init();
	int count = session ? libssh2_session_supported_algs(session, LIBSSH2_METHOD_HOSTKEY, &algs) : -1;
	if (count < 0) {
		fprintf(stderr, "libssh2 cannot list its host key algorithms\n");
		return 2;
	}
	for (int i = 0; i < count; i++)
		printf("host key algorithm: %s\n", algs[i]);
	for (size_t i = 0; i < sizeof(required) / sizeof(*required); i++) {
		if (!has(algs, count, required[i])) {
			fprintf(stderr, "libssh2 lacks %s\n", required[i]);
			failed = 1;
		}
	}
	for (size_t i = 0; i < sizeof(refused) / sizeof(*refused); i++) {
		if (has(algs, count, refused[i])) {
			fprintf(stderr, "libssh2 still accepts %s, which OpenSSH no longer offers by default\n", refused[i]);
			failed = 1;
		}
	}
	libssh2_free(session, algs);
	libssh2_session_free(session);
	libssh2_exit();
	return failed;
}
