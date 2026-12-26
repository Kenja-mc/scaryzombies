# One image for both roles: a dedicated NeoForge server and a real client on a virtual display.
FROM eclipse-temurin:21-jre-noble
# VirtualGL renders the virtual display on a real GPU.
ADD https://github.com/VirtualGL/virtualgl/releases/download/3.1.5/virtualgl_3.1.5_amd64.deb /tmp/virtualgl.deb
RUN apt-get update && apt-get install -y --no-install-recommends \
        python3 python3-pip xvfb openbox xdotool ffmpeg procps \
        libgl1 libgl1-mesa-dri libglx-mesa0 libegl1 libopenal1 libxcursor1 libxi6 libxrandr2 libxinerama1 libxxf86vm1 libflite1 \
    && apt-get install -y --no-install-recommends /tmp/virtualgl.deb && rm /tmp/virtualgl.deb \
    && pip install --break-system-packages --no-cache-dir 'portablemc==4.*' && rm -rf /var/lib/apt/lists/*
ARG NEO_VERSION
ENV NEO_VERSION=${NEO_VERSION}
ADD https://maven.neoforged.net/releases/net/neoforged/neoforge/${NEO_VERSION}/neoforge-${NEO_VERSION}-installer.jar /opt/installer.jar
ADD https://github.com/packwiz/packwiz-installer-bootstrap/releases/download/v0.0.3/packwiz-installer-bootstrap.jar /opt/packwiz-bootstrap.jar
# Pinned, because looking up the newest version on every run hits GitHub's hourly limit.
ADD https://github.com/packwiz/packwiz-installer/releases/download/v0.5.14/packwiz-installer.jar /opt/packwiz-installer.jar
RUN java -jar /opt/installer.jar --installServer /opt/server >/dev/null && rm -f /opt/server/*.log
RUN portablemc --main-dir /opt/client start --dry --jvm "$(command -v java)" neoforge:${NEO_VERSION}
COPY server.sh e2e.py bench.py /e2e/
