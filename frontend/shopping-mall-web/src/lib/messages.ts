// 여러 화면에서 같이 쓰는 사용자 문구 (디자인 규칙집 5장: 무슨 일 + 다음에 할 일)
export const MESSAGES = {
    network: "연결이 원활하지 않습니다. 잠시 후 다시 시도해 주세요.",
    retryLater: "잠시 후 다시 시도해 주세요.",
} as const;

// 서버가 보낸 문구는 개발 용어일 수 있어 화면에 그대로 띄우지 않고 콘솔에만 남긴다
export function logServerMessage(context: string, body: unknown) {
    const message = (body as { message?: unknown } | null)?.message;
    if (typeof message === "string" && message) console.warn(`[${context}] ${message}`);
}
