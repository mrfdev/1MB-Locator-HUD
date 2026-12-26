#!/usr/bin/env sh
set -eu

ROOT_DIR=$(CDPATH='' cd -- "$(dirname -- "$0")/.." && pwd)

fail() {
    echo "ERROR: $*" >&2
    exit 1
}

# Caller flags must not replace the validated toolchains or re-enable downloads.
reject_java_property() {
    case "${1%%=*}" in
        org.gradle.java.*|org.gradle.project.org.gradle.java.*)
            fail "Java toolchain properties are managed by this launcher; use ONE_MB_BUILD_JAVA_HOME and ONE_MB_TEST_JAVA_HOME for installed JDK overrides."
            ;;
    esac
}

property_argument=false
for argument in "$@"; do
    if [ "$property_argument" = true ]; then
        reject_java_property "$argument"
        property_argument=false
        continue
    fi
    case "$argument" in
        -D|-P|--system-prop|--project-prop) property_argument=true ;;
        -D?*) reject_java_property "${argument#-D}" ;;
        -P?*) reject_java_property "${argument#-P}" ;;
        --system-prop=*|--project-prop=*) reject_java_property "${argument#*=}" ;;
    esac
done

resolve_oracle_jdk() {
    required_major=$1
    selected_home=$2
    override_name=$3
    if [ -z "$selected_home" ]; then
        [ -x /usr/libexec/java_home ] \
            || fail "Set $override_name to an installed Oracle JDK $required_major."
        selected_home=$(/usr/libexec/java_home -F -v "$required_major" 2>/dev/null) \
            || fail "No installed JDK $required_major found. Set $override_name to an Oracle JDK $required_major."
    fi
    [ -x "$selected_home/bin/java" ] && [ -x "$selected_home/bin/javac" ] && [ -f "$selected_home/release" ] \
        || fail "Not a complete JDK: $selected_home"
    selected_version=$(sed -n 's/^JAVA_VERSION="\(.*\)"$/\1/p' "$selected_home/release")
    selected_vendor=$(sed -n 's/^IMPLEMENTOR="\(.*\)"$/\1/p' "$selected_home/release")
    case "$selected_version" in
        "$required_major"|"$required_major".*) ;;
        *) fail "$override_name requires Java $required_major, found '$selected_version' at $selected_home." ;;
    esac
    [ "$selected_vendor" = 'Oracle Corporation' ] \
        || fail "$override_name requires Oracle Corporation, found '$selected_vendor' at $selected_home."
    printf '%s\n' "$selected_home"
}

ONE_MB_BUILD_JAVA_HOME=$(resolve_oracle_jdk 25 "${ONE_MB_BUILD_JAVA_HOME:-}" ONE_MB_BUILD_JAVA_HOME)
ONE_MB_TEST_JAVA_HOME=$(resolve_oracle_jdk 27 "${ONE_MB_TEST_JAVA_HOME:-}" ONE_MB_TEST_JAVA_HOME)
export ONE_MB_BUILD_JAVA_HOME ONE_MB_TEST_JAVA_HOME
export JAVA_HOME="$ONE_MB_BUILD_JAVA_HOME"
export PATH="$JAVA_HOME/bin:$PATH"

if [ -n "${ONE_MB_GRADLE_BIN:-}" ]; then
    GRADLE_COMMAND=$ONE_MB_GRADLE_BIN
elif [ -x "$ROOT_DIR/gradlew" ]; then
    GRADLE_COMMAND=$ROOT_DIR/gradlew
elif command -v gradle >/dev/null 2>&1; then
    GRADLE_COMMAND=$(command -v gradle)
else
    fail "No Gradle executable found. Set ONE_MB_GRADLE_BIN or install Gradle."
fi

# Resolve paths afresh on every invocation, including after Oracle patch updates.
# Command-line system properties override stale user-home Gradle JDK settings.
exec "$GRADLE_COMMAND" \
    "-Dorg.gradle.java.home=$ONE_MB_BUILD_JAVA_HOME" \
    "-Dorg.gradle.java.installations.paths=$ONE_MB_BUILD_JAVA_HOME,$ONE_MB_TEST_JAVA_HOME" \
    -Dorg.gradle.java.installations.auto-detect=false \
    -Dorg.gradle.java.installations.auto-download=false \
    "$@"
