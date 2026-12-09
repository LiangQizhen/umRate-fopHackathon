FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY . .
RUN mkdir -p out && javac -d out $(find src -name "*.java") && cp -r data seed-data
EXPOSE 8080
# A cloud disk mounted at /app/data starts empty: copy the starting data in on the first run only.
CMD ["sh", "-c", "if [ ! -f data/users.txt ]; then mkdir -p data && cp -r seed-data/. data/; fi; exec java -cp out umrate.Main"]
