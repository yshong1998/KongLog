# 프론트엔드(Next.js) 이미지. 저장소 루트에서 만든다. 마지막 인자 frontend가 빌드 대상 폴더다.
#   docker build -f infra/docker/frontend.Dockerfile -t konglog-frontend:local frontend
# 백엔드 주소는 만들 때가 아니라 띄울 때 환경 변수 API_BASE_URL로 정한다. 방법은 infra/README.md에 있다.
# 사이트 주소는 만들 때 정한다. 배포용 이미지는 --build-arg를 붙여 만든다. 붙이지 않으면 http://localhost:3000이 들어간다.
#   docker build -f infra/docker/frontend.Dockerfile --build-arg NEXT_PUBLIC_SITE_URL=https://konglog.my -t konglog-frontend:local frontend
# 이미지에 넣지 않을 파일은 옆의 frontend.Dockerfile.dockerignore에 적는다.

# 1단계: 빌드에 필요한 패키지를 모두 받는다(개발용 포함).
FROM node:22-bookworm-slim AS deps
WORKDIR /app
# 패키지 목록만 먼저 복사한다. 코드만 바뀐 빌드에서는 이 단계를 다시 하지 않는다.
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci

# 2단계: 배포용으로 빌드한다. 백엔드가 떠 있지 않아도 된다.
# 빌드하면 실행에 필요한 것만 .next/standalone 폴더에 모인다(frontend/next.config.ts의 output: "standalone").
# 서버(server.js), 쓰는 패키지, 프론트엔드가 실행 중에 직접 읽는 소스 파일이 그 안에 들어 있다.
FROM node:22-bookworm-slim AS build
WORKDIR /app
ENV NEXT_TELEMETRY_DISABLED=1
COPY --from=deps /app/node_modules ./node_modules
COPY . .
# 사이트 주소. 사이트맵, robots.txt, 공유용 주소에 들어간다. 빌드할 때 코드에 굳어서, 띄울 때 넣으면 반영되지 않는다.
# 넘기지 않으면 프론트엔드가 http://localhost:3000을 쓴다. 풀 리퀘스트의 검사와 내 컴퓨터에서는 넘기지 않아도 된다.
# ARG로 받은 값은 이 단계의 RUN에 환경 변수로 전달된다. 최종 이미지의 환경 변수에는 남지 않는다.
ARG NEXT_PUBLIC_SITE_URL
# public 폴더가 없어도 마지막 단계의 복사가 실패하지 않게 빈 폴더를 만들어 둔다.
RUN mkdir -p public && npm run build

# 3단계: 실행에 필요한 것만 담는다. 무엇이 필요한지는 Next.js가 빌드할 때 골랐다. 여기에는 파일 이름을 적지 않는다.
FROM node:22-bookworm-slim
WORKDIR /app
ENV NODE_ENV=production
ENV NEXT_TELEMETRY_DISABLED=1
# 컨테이너 밖에서 들어오는 요청을 받으려면 localhost가 아니라 0.0.0.0에서 들어야 한다.
ENV HOSTNAME=0.0.0.0
ENV PORT=3000

# standalone 폴더의 내용이 /app 바로 아래에 오게 복사한다. server.js가 자기 폴더를 기준으로 파일을 읽는다.
COPY --from=build --exclude=.next /app/.next/standalone ./
# Next.js가 실행 중에 캐시를 .next 아래에 쓰므로 이 폴더만 실행 계정이 쓸 수 있게 한다.
COPY --from=build --chown=node:node /app/.next/standalone/.next ./.next
# 브라우저가 받는 CSS와 JS, public 폴더는 standalone 폴더에 들어 있지 않아서 따로 복사한다.
COPY --from=build /app/.next/static ./.next/static
COPY --from=build /app/public ./public

# root가 아닌 계정으로 실행한다. node 계정은 기반 이미지에 들어 있다.
USER node

EXPOSE 3000
# npm을 거치지 않고 바로 실행한다. 멈추라는 신호가 Next.js에 바로 전달된다.
CMD ["node", "server.js"]
