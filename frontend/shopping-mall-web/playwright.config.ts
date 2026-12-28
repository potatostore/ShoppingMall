import { defineConfig } from "@playwright/test";

// 화면 캡처 (README "화면 캡처"). 먼저 npm run build 를 해야 한다
export default defineConfig({
    testDir: "./e2e",
    fullyParallel: true,
    retries: 0, // 재시도로 실패를 숨기지 않는다
    forbidOnly: Boolean(process.env.CI),
    reporter: "list",
    use: {
        baseURL: "http://localhost:3000",
        // CI 는 함께 내려받은 Chromium, 내 PC 는 설치된 Edge (PW_CHANNEL=chrome 으로 바꿀 수 있다)
        channel: process.env.CI ? undefined : (process.env.PW_CHANNEL ?? "msedge"),
        locale: "ko-KR",
        // 날짜 입력칸의 형식은 locale 이 아니라 브라우저 언어를 따른다
        launchOptions: { args: ["--lang=ko-KR"] },
        timezoneId: "Asia/Seoul",
        contextOptions: { reducedMotion: "reduce" },
    },
    webServer: [
        { command: "node e2e/mock-api.mjs", url: "http://localhost:8080/health", reuseExistingServer: false },
        {
            command: "npm run start",
            url: "http://localhost:3000/login",
            // 이미 떠 있는 서버(진짜 백엔드에 붙어 있을 수 있다)는 쓰지 않는다
            reuseExistingServer: false,
            env: { API_INTERNAL_URL: "http://localhost:8080/api/v1" },
        },
    ],
});
