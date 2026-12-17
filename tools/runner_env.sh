# Tools for jobs on the Ubuntu machine (self-hosted runner "eyesafekids"), installed once into
# ~/.esk-tools without sudo: uv (Python 3.12 + packages), gh (GitHub CLI). Use: source tools/runner_env.sh
set -e
T="$HOME/.esk-tools"
mkdir -p "$T/bin"
export PATH="$T/bin:$PATH"
if ! command -v uv >/dev/null 2>&1; then
  curl -LsSf https://astral.sh/uv/install.sh | env UV_INSTALL_DIR="$T/bin" INSTALLER_NO_MODIFY_PATH=1 sh >/dev/null
fi
if ! command -v gh >/dev/null 2>&1; then
  V=2.63.2
  curl -sL "https://github.com/cli/cli/releases/download/v${V}/gh_${V}_linux_amd64.tar.gz" | tar xz -C "$T"
  cp "$T/gh_${V}_linux_amd64/bin/gh" "$T/bin/gh"
fi
if [ ! -x "$T/venv/bin/python" ]; then uv venv -q -p 3.12 "$T/venv"; fi
export VIRTUAL_ENV="$T/venv"
export PATH="$T/venv/bin:$PATH"
if [ -n "$GITHUB_PATH" ]; then echo "$T/venv/bin" >> "$GITHUB_PATH"; echo "$T/bin" >> "$GITHUB_PATH"; fi
need() { uv pip install -q --python "$T/venv/bin/python" "$@"; }
set +e
