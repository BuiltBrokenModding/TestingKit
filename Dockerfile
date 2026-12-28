FROM eclipse-temurin:8-jdk-jammy

RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install --no-install-recommends --yes \
        ca-certificates \
        fontconfig \
        fonts-dejavu-core \
        libasound2 \
        libgl1 \
        libgl1-mesa-dri \
        libx11-6 \
        libxcursor1 \
        libxext6 \
        libxfixes3 \
        libxi6 \
        libxinerama1 \
        libxrandr2 \
        libxrender1 \
        libxss1 \
        libxtst6 \
        libxxf86vm1 \
        mesa-utils \
        xauth \
        xvfb \
    && rm -rf /var/lib/apt/lists/*

RUN groupadd --gid 10001 minecraft \
    && useradd --uid 10001 --gid minecraft --create-home --shell /usr/sbin/nologin minecraft

WORKDIR /workspace
COPY --chown=minecraft:minecraft . /workspace

RUN mkdir -p /home/minecraft/.gradle .tests/client \
    && chown -R minecraft:minecraft /home/minecraft/.gradle .tests

ENV LIBGL_ALWAYS_SOFTWARE=1 \
    GALLIUM_DRIVER=llvmpipe

USER minecraft

EXPOSE 9090

CMD ["xvfb-run", "-a", "-s", "-screen 0 1280x720x24", "java", "-classpath", "gradle/wrapper/gradle-wrapper.jar", "org.gradle.wrapper.GradleWrapperMain", "runClient", "-PtestkitHarnessBind=0.0.0.0"]