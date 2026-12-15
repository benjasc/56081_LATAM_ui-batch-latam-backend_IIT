FROM us-docker.pkg.dev/iaas-gcr-reg-prd-ad3d/golden/csa-platform/openjre:adoptopenjre21.0.13.1_2

ENV USER=efx_container_user
ENV LOG_PATH=/home/efx_container_user
USER ${USER}

#Arguments for Build Metadata
ARG GIT_COMMIT
ARG GIT_URL
ARG GIT_BRANCH
ARG BUILD_NUMBER
ARG BUILD_URL

LABEL maintainer="wilson.salinas@equifax.com" \
      GIT_COMMIT="${GIT_COMMIT}" \
      GIT_URL="${GIT_URL}" \
      GIT_BRANCH="${GIT_BRANCH}" \
      BUILD_NUMBER="${BUILD_NUMBER}" \
      BUILD_URL="${BUILD_URL}"

WORKDIR /app

# Argument for JAR file
ARG ARTIFACT_FOLDER=/app
ARG ARTIFACT_NAME=app.jar

ENV ARTIFACT_PATH=${ARTIFACT_FOLDER}/${ARTIFACT_NAME}
ENV JVM_ARGS=

# Arguments for pulling JAR file
ARG APP_NAME      # Provided by the build pipeline
ARG APP_VERSION   # Provided by the build pipeline
ARG REPO_NAME=int-cl-decis-maven-group
ARG NEXUS_ARTIFACT=

COPY ui-batch-latam-backend-rest-service/target/*.jar /app/app.jar

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "java ${JVM_ARGS} ${JAVA_TOOL_OPTIONS} -jar ${ARTIFACT_PATH}"]
