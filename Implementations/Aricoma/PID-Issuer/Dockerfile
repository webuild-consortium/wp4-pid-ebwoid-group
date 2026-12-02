FROM amazoncorretto:21.0.13-alpine
ENV TZ="UTC"

WORKDIR /opt

RUN adduser --home /home/aricoma-app-admin --uid 1001 --shell /bin/sh -k /dev/null -D aricoma-app-admin

COPY build/libs/issuer.jar /opt/app.jar
RUN chown aricoma-app-admin:aricoma-app-admin /opt/app.jar

USER 1001
EXPOSE 8080 9000

ENTRYPOINT ["java", "-jar", "/opt/app.jar"]
