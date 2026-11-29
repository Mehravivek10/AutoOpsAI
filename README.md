# AutoOpsAI

Full-stack resource monitoring and dashboard generation platform.

## Backend
```bash
cd backend
./mvnw spring-boot:run
```
Configure PostgreSQL with `DB_URL`, `DB_USER`, and `DB_PASSWORD`.

## Frontend
```bash
cd frontend
npm install
npm run dev
```

## Docker
Build the backend jar first, then run the stack:
```bash
cd backend && ./mvnw clean package -DskipTests
cd ..
docker compose -f docker/docker-compose.yml up --build
```

