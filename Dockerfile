FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY target/jira-scraper-jar-with-dependencies.jar /app/app.jar
CMD ["java","-jar","/app/app.jar","--help"]
