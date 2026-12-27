#!/bin/sh
# Runs the server in a loop, so a test can restart it with the "stop" command.
set -e
mkdir -p /srv/mc && cd /srv/mc
cp -r /opt/server/. .
if [ -f /pack/pack.toml ]; then
    java -jar /opt/packwiz-bootstrap.jar -bootstrap-no-update -bootstrap-main-jar /opt/packwiz-installer.jar -g -s server /pack/pack.toml
else
    mkdir -p mods && cp /jar/*.jar mods/
fi
[ -z "$BENCH" ] || cp /bench/*.jar mods/
echo eula=true > eula.txt
echo "-Xmx2500M" > user_jvm_args.txt
cat > server.properties <<EOF
level-type=${LEVEL_TYPE:-minecraft\\:flat}
level-seed=scary
difficulty=normal
gamemode=survival
online-mode=false
enforce-secure-profile=false
enable-rcon=true
rcon.password=e2e
spawn-protection=0
view-distance=10
simulation-distance=10
broadcast-rcon-to-ops=false
EOF
while true; do
    java @user_jvm_args.txt @libraries/net/neoforged/neoforge/${NEO_VERSION}/unix_args.txt nogui || exit 1
    sleep 1
done
