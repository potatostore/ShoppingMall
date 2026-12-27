export type LookItem = {
    id: string;
    productId: number;
    name: string;
    price: number;
    // 실금이 닿는 옷 위의 점 (가운데 4:5 영역 기준 %)
    x: number;
    y: number;
    side: "left" | "right";
};

export type ModelSpan = { left: number; right: number };

export type Look = {
    number: string;
    folio: string;
    kicker: string;
    title: string;
    subtitle: string;
    theme: "light" | "dark";
    image: string;
    alt: string;
    span?: ModelSpan;
    items: LookItem[];
};

import { SITE } from "@/lib/site";

export const MODEL_SPAN: ModelSpan = { left: 0.3, right: 0.7 };

export const ISSUE = {
    masthead: SITE.name,
    issueNo: "제1호",
    season: "2026 가을·겨울",
    city: "서울",
    coverImage: "/magazine/look-3.jpg",
    coverAlt: "검은 스튜디오에서 짙은 작업 재킷과 흰 티셔츠, 회색 데님을 입고 선 표지 모델",
    coverHeadline: "흑백으로 읽는 겨울",
    coverSubline: "형태와 질감만으로 완성한 네 가지 겨울 실루엣",
    manifestoQuote: "색은 덜고, 선은 또렷하게.",
    manifestoBody:
        "장식을 덜어낸 자리에는 원단의 결, 어깨의 각도, 그리고 옷을 입은 사람의 태도만 남습니다. 이번 호는 흑과 백의 경계 위에서 겨울 옷의 본질을 기록합니다.",
};

export const COMPANY = {
    contacts: [
        { label: "대표전화", value: "02-000-0000" },
        { label: "이메일", value: "help@example.com" },
        { label: "주소", value: "서울특별시 (주소 입력 예정)" },
    ],
};

export const LOOKS: Look[] = [
    {
        number: "01",
        folio: "04",
        kicker: "겨울의 재단",
        title: "겨울의 실루엣",
        subtitle: "길게 떨어지는 블랙 울 코트와 정제된 레이어링",
        theme: "light",
        image: "/magazine/look-1.svg",
        alt: "검정 싱글 롱 코트와 울 니트, 스트레이트 슬랙스, 레더 부츠를 입은 모델",
        items: [
            { id: "knit", productId: 1, name: "라운드 울 니트", price: 69000, x: 52, y: 31, side: "right" },
            { id: "coat", productId: 2, name: "싱글 롱 코트", price: 189000, x: 38, y: 46, side: "left" },
            { id: "slacks", productId: 3, name: "스트레이트 슬랙스", price: 59000, x: 54, y: 71, side: "right" },
            { id: "boots", productId: 4, name: "레더 앵클 부츠", price: 129000, x: 44, y: 89, side: "left" },
        ],
    },
    {
        number: "02",
        folio: "05",
        kicker: "빳빳함과 주름",
        title: "단단함과 흐름",
        subtitle: "단단한 화이트 포플린과 주름 스커트의 대비",
        theme: "light",
        image: "/magazine/look-2.svg",
        alt: "흰 오버 셔츠와 짙은 회색 주름 치마, 작은 숄더백, 로퍼를 입은 모델",
        span: { left: 0.3, right: 0.78 },
        items: [
            { id: "shirt", productId: 5, name: "코튼 오버 셔츠", price: 49000, x: 41, y: 35, side: "left" },
            { id: "bag", productId: 6, name: "미니 숄더백", price: 79000, x: 70, y: 55, side: "right" },
            { id: "skirt", productId: 7, name: "플리츠 롱 스커트", price: 65000, x: 42, y: 69, side: "left" },
            { id: "loafers", productId: 8, name: "페니 로퍼", price: 99000, x: 55, y: 89, side: "right" },
        ],
    },
    {
        number: "03",
        folio: "06",
        kicker: "어둠 속 작업복",
        title: "해가 진 뒤",
        subtitle: "어둠 속에서 윤곽이 살아나는 워크 재킷과 데님",
        theme: "dark",
        image: "/magazine/look-3.jpg",
        alt: "짙은 작업 재킷과 흰 티셔츠, 회색 데님, 낮은 운동화를 입은 모델",
        span: { left: 0.31, right: 0.69 },
        items: [
            { id: "tee", productId: 9, name: "헤비 코튼 티셔츠", price: 29000, x: 51, y: 33, side: "right" },
            { id: "jacket", productId: 10, name: "포켓 워크 재킷", price: 119000, x: 41, y: 42, side: "left" },
            { id: "denim", productId: 11, name: "스트레이트 데님", price: 72000, x: 53, y: 69, side: "right" },
            { id: "sneakers", productId: 12, name: "로우 스니커즈", price: 59000, x: 45, y: 90, side: "left" },
        ],
    },
    {
        number: "04",
        folio: "07",
        kicker: "긴 비례",
        title: "건축적인 코트",
        subtitle: "볼륨감 있는 트렌치와 와이드 팬츠의 직선적 비례",
        theme: "light",
        image: "/magazine/look-4.svg",
        alt: "은회색 더블 트렌치코트와 줄무늬 티셔츠, 검정 통바지, 더비 구두를 입은 모델",
        items: [
            { id: "stripe", productId: 13, name: "스트라이프 티셔츠", price: 35000, x: 52, y: 33, side: "right" },
            { id: "trench", productId: 14, name: "더블 트렌치코트", price: 219000, x: 37, y: 46, side: "left" },
            { id: "wide", productId: 15, name: "와이드 치노 팬츠", price: 79000, x: 56, y: 72, side: "right" },
            { id: "derby", productId: 16, name: "더비 슈즈", price: 139000, x: 44, y: 89, side: "left" },
        ],
    },
];

export const BOOK_PAGES = [0, 2, 4, 6] as const;
// 세로 화면: 표지 → 목차 → 편집자의 글 → 화보 4쪽 → 뒤표지 (모든 쪽에 갈 수 있어야 한다)
export const SHEET_PAGES = [0, 2, 3, 4, 5, 6, 7, 1] as const;

export function clampPage(page: number): number {
    if (!Number.isInteger(page)) return 0;
    return Math.min(Math.max(page, 0), 7);
}

export function toBookPage(page: number): number {
    if (page <= 1) return 0;
    if (page <= 3) return 2;
    if (page <= 5) return 4;
    return 6;
}

export function getProductEditorialImage(productId: number): string {
    const found = LOOKS.find((look) => look.items.some((item) => item.productId === productId));
    if (found) return found.image;
    const index = Math.abs(productId - 1) % LOOKS.length;
    return LOOKS[index].image;
}
