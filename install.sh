#!/usr/bin/env bash
set -euo pipefail

APP_NAME=ai
INSTALL_DIR=/opt/shell-ai
BIN=/usr/local/bin/$APP_NAME

echo ">> Instalando $APP_NAME ..."
sudo mkdir -p "$INSTALL_DIR"
sudo cp build/libs/shell-cli.jar "$INSTALL_DIR/shell-ai.jar"
sudo chmod +x "$INSTALL_DIR/shell-ai.jar"

sudo tee "$BIN" >/dev/null <<'SH'
#!/usr/bin/env bash
exec java \
  --enable-native-access=ALL-UNNAMED \
  -Dspring.main.banner-mode=off \
  -Dspring.main.log-startup-info=false \
  -Dlogging.level.root=ERROR \
  -Dlogging.level.org.springframework=ERROR \
  -Dlogging.level.org.springframework.boot=ERROR \
  -Dlogging.level.org.jline=ERROR \
  -Dorg.jline.terminal.provider=jna \
  -jar /opt/shell-ai/shell-ai.jar "$@"
SH
sudo chmod +x "$BIN"

echo ">> OK. Execute: $APP_NAME ask -t Oi"
