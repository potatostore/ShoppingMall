// 백엔드는 시각 필드(createdAt, likedAt)를 ISO-8601 UTC 문자열("2026-09-08T15:30:00Z",
// 마이크로초 "2026-09-08T15:30:00.123456Z", null 가능)로 내려준다.
// 화면에서는 SSR(Node, UTC 일 수 있음)과 브라우저 어디서나 같은 한국 시간으로 보이도록
// 실행 환경 시간대에 기대지 않고 timeZone: "Asia/Seoul" 을 명시해 포맷한다.
// birthday("YYYY-MM-DD") 같은 달력 날짜는 시각이 아니므로 이 파일의 함수에 넣지 않는다 (시간대 변환 금지)

const KST_TIME_ZONE = "Asia/Seoul";

const dateFormatter = new Intl.DateTimeFormat("ko-KR", {
    timeZone: KST_TIME_ZONE,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
});

const dateTimeFormatter = new Intl.DateTimeFormat("ko-KR", {
    timeZone: KST_TIME_ZONE,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
});

// 날짜 + 시각(필수) + 소수점 초(선택) + 오프셋(선택). 날짜만 있는 문자열은 시각이 아니므로 받지 않는다
const TIMESTAMP_PATTERN = /^(\d{4}-\d{2}-\d{2})[T ](\d{2}:\d{2})(?::(\d{2})(?:\.(\d+))?)?(Z|[+-]\d{2}(?::?\d{2})?)?$/i;

// 유효하지 않거나 null 이면 undefined. 오프셋이 없는 구 UTC 문자열은 Z 를 보정한다
export function parseUtcTimestamp(value?: string | null): Date | undefined {
    if (!value) return undefined;

    const match = TIMESTAMP_PATTERN.exec(value.trim());
    if (!match) return undefined;

    const [, day, hourMinute, second = "00", fraction = "", offset] = match;
    // 마이크로초(6자리)는 밀리초(3자리)까지만 자른다
    const millis = fraction.padEnd(3, "0").slice(0, 3);
    let zone = "Z";
    if (offset && offset.toUpperCase() !== "Z") {
        const digits = offset.slice(1).replace(":", "");
        zone = `${offset[0]}${digits.slice(0, 2)}:${digits.slice(2).padEnd(2, "0")}`;
    }

    const date = new Date(`${day}T${hourMinute}:${second}.${millis}${zone}`);
    return Number.isNaN(date.getTime()) ? undefined : date;
}

function formatParts(formatter: Intl.DateTimeFormat, date: Date) {
    return Object.fromEntries(formatter.formatToParts(date).map((part) => [part.type, part.value]));
}

// 예: "2026-09-08T15:30:00Z" -> "2026. 09. 09."
export function formatKstDate(value?: string | null): string | undefined {
    const date = parseUtcTimestamp(value);
    if (!date) return undefined;
    const { year, month, day } = formatParts(dateFormatter, date);
    return `${year}. ${month}. ${day}.`;
}

// 예: "2026-09-08T15:30:00Z" -> "2026. 09. 09. 00:30"
export function formatKstDateTime(value?: string | null): string | undefined {
    const date = parseUtcTimestamp(value);
    if (!date) return undefined;
    const { year, month, day, hour, minute } = formatParts(dateTimeFormatter, date);
    return `${year}. ${month}. ${day}. ${hour}:${minute}`;
}
