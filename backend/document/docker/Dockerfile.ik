FROM elasticsearch:7.17.3
# The bundled JVM fails to detect controllers on some cgroup v2 hosts.
ENV JDK_JAVA_OPTIONS="-XX:-UseContainerSupport"
ADD --checksum=sha256:24ff5044e9132299b568fb47a2f8732d4091a93dcf23d06c747d6af1092cb5d7 --chmod=644 https://release.infinilabs.com/analysis-ik/stable/elasticsearch-analysis-ik-7.17.3.zip /tmp/ik.zip
RUN bin/elasticsearch-plugin install --batch file:///tmp/ik.zip
