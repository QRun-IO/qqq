FROM public.ecr.aws/lambda/java:21@sha256:11fbda777b26755274f32528b4a76e7c964bca43c08a0131621e70ca058c8b7b

# Build with -PbuildShadedJar. Copy one version explicitly to exclude test and backup jars.
RUN mkdir -p "${LAMBDA_TASK_ROOT}/lib" && chmod 0755 "${LAMBDA_TASK_ROOT}/lib"
ARG JAR_FILE
COPY --chmod=0444 target/${JAR_FILE} "${LAMBDA_TASK_ROOT}/lib/qqq-middleware-lambda.jar"

ENV JAVA_TOOL_OPTIONS="-Dlog4j2.configurationFile=classpath:qqq-lambda-log4j2.xml"
USER 65532:65532
CMD [ "com.kingsrook.qqq.lambda.examples.ExampleLambdaHandler::handleRequest" ]
