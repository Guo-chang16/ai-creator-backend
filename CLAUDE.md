# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

AI Passage Creator - A multi-agent AI article generation system built with Spring Boot and Spring AI Alibaba. The system uses 5 collaborative agents to automate the entire workflow from topic selection, outline generation, content creation to image insertion.

## Tech Stack

- **Backend**: Java 21, Spring Boot 3.5.9, Spring AI Alibaba 1.1.0
- **Frontend**: Vue 3.5, TypeScript 5.8, Vite 7.0, Ant Design Vue 4.2
- **Database**: MySQL 8.0, Redis 7.x
- **ORM**: MyBatis-Flex 1.11.1

## Common Commands

### Backend (Java/Maven)

```bash
# Start development server
mvn spring-boot:run

# Build the project
mvn clean package

# Run tests
mvn test

# Run a single test class
mvn test -Dtest=MainApplicationTests

# Run a single test method
mvn test -Dtest=MainApplicationTests#testMethod
```

### Frontend (Vue/Node)

```bash
cd frontend

# Install dependencies
npm install

# Start development server
npm run dev

# Build for production
npm run build

# Type checking
npm run type-check

# Lint and fix
npm run lint

# Format code
npm run format

# Generate API types from OpenAPI
npm run openapi2ts
```

### Docker Deployment

```bash
# Copy and configure environment
cp .env.example .env
# Edit .env with required API keys (DASHSCOPE_API_KEY, PEXELS_API_KEY)

# Start all services
./start.sh
# OR
docker compose up -d --build

# View logs
docker compose logs -f backend
docker compose logs -f frontend

# Stop all services
docker compose down
```

## Architecture

### Multi-Agent System

The core architecture uses Spring AI Alibaba's StateGraph for agent orchestration. The workflow consists of 3 phases:

1. **Phase 1**: Topic → Generate 3-5 title options (TitleGeneratorAgent)
2. **Phase 2**: Title → Generate outline (OutlineGeneratorAgent)
3. **Phase 3**: Outline → Generate content + images (ContentGeneratorAgent → ImageAnalyzerAgent → ParallelImageGenerator → ContentMergerAgent)

Key orchestrator: `ArticleAgentOrchestrator.java` builds StateGraphs for each phase and manages the flow between agents.

### Image Strategy Pattern

Multiple image sources are supported via the `ImageSearchService` interface:
- **Pexels**: Stock photo search
- **NanoBanana**: Gemini AI image generation (VIP)
- **Mermaid**: Diagram generation
- **Iconify**: Icon search
- **EmojiPack**: Meme/sticker search
- **SvgDiagram**: SVG concept diagrams (VIP)
- **Picsum**: Fallback random images

The `ImageServiceStrategy` class auto-registers all implementations and handles fallback logic.

### Real-time Communication

SSE (Server-Sent Events) streams progress to the frontend:
- `AGENT2_STREAMING`: Outline generation progress
- `AGENT3_STREAMING`: Content generation progress
- `IMAGE_COMPLETE`: Single image generated
- `MERGE_COMPLETE`: Final article assembled

## Configuration

### Backend Configuration

Main config: `src/main/resources/application.yml`
- Local overrides: `src/main/resources/application-local.yml` (gitignored)
- Production: `src/main/resources/application-prod.yml`

Required API Keys (in .env or application-local.yml):
- `DASHSCOPE_API_KEY`: Tongyi Qianwen LLM (required)
- `PEXELS_API_KEY`: Image search (required)
- `NANO_BANANA_API_KEY`: Gemini image generation (optional)
- `STRIPE_API_KEY`: Payment processing (optional)
- `TENCENT_COS_SECRET_ID/KEY`: Image storage (optional)

### Database

SQL scripts in `sql/` directory:
- `create_table.sql`: Main schema
- `init_database.sql`: Test data (admin/12345678, user/12345678)
- Incremental migrations: `add_*.sql`

Default local database: `jdbc:mysql://localhost:3306/ai_passage_creator`

## Project Structure

```
src/main/java/com/yupi/template/
├── agent/                    # Multi-agent orchestration
│   ├── agents/              # Individual agent implementations
│   ├── parallel/            # Parallel image generation
│   └── ArticleAgentOrchestrator.java
├── service/                 # Business logic
│   ├── ArticleAgentService.java
│   ├── ImageServiceStrategy.java
│   └── *Service.java        # Various service implementations
├── controller/              # REST API controllers
├── model/                   # DTOs, entities, enums
├── mapper/                  # MyBatis-Flex mappers
├── aop/                     # Agent execution logging
└── config/                  # Configuration classes

frontend/src/
├── pages/                   # Vue page components
├── components/              # Shared components
├── api/                     # API client
└── stores/                  # Pinia state management
```

## Development Notes

- **Agent execution logging**: The `@AgentExecution` annotation triggers automatic logging via `AgentExecutionAspect`
- **ThreadLocal context**: `StreamHandlerContext` passes SSE handlers through agent execution
- **Image placeholders**: Content is generated with `<!-- IMAGE:n -->` placeholders before images are inserted
- **Session storage**: Spring Session with Redis (30-day expiration)
- **CORS**: Configured in `CorsConfig.java` for local development

## Testing

```bash
# Backend tests
mvn test

# Frontend tests (if available)
cd frontend
npm run type-check
```

## API Documentation

Knife4j/OpenAPI docs available at:
- Local: http://localhost:8567/api/doc.html
- Docker: http://localhost:8123/api/doc.html
