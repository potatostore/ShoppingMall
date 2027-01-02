import Image from "next/image";
import Link from "next/link";
import { COMPANY, ISSUE } from "./content";

// 뒤표지 장식용 바코드 (읽히는 정보가 아니므로 숨김)
function Barcode() {
    const bars = [2, 1, 3, 1, 1, 2, 1, 3, 2, 1, 1, 2, 3, 1, 2, 1, 1, 3, 1, 2, 1, 2, 1, 3, 1, 1, 2];
    let x = 0;

    return (
        <svg width="92" height="28" viewBox="0 0 92 28" aria-hidden="true" className="text-ink">
            {bars.map((w, idx) => {
                const rect =
                    idx % 2 === 0 ? <rect key={idx} x={x} y={0} width={w * 2} height={28} fill="currentColor" /> : null;
                x += w * 2 + 1;
                return rect;
            })}
        </svg>
    );
}

// 잡지 뒤표지 (흰 바탕 — 오른쪽 검정 앞표지와 대비)
export function BackCoverPage() {
    return (
        <section className="relative flex h-full w-full flex-col justify-between bg-background p-7 text-ink sm:p-10 lg:p-12">
            <header className="flex items-start justify-between gap-4 border-b border-line-strong pb-5">
                <div>
                    <p className="font-display text-2xl font-normal text-ink">{ISSUE.masthead}</p>
                    <p className="mt-1 text-xs text-ink-muted">
                        {ISSUE.issueNo} · {ISSUE.season}
                    </p>
                </div>
                <span className="pr-44 text-[11px] text-ink-muted book:pr-0">뒤표지</span>
            </header>

            <div className="my-auto max-w-md py-8">
                <p className="text-xs text-ink-muted">발행 정보</p>
                <p className="mt-4 font-display text-3xl font-normal leading-snug text-ink sm:text-4xl">
                    “{ISSUE.manifestoQuote}”
                </p>
                <p className="mt-5 text-sm leading-relaxed text-ink-secondary">{ISSUE.manifestoBody}</p>

                <dl className="mt-8 space-y-2 border-t border-line pt-5 text-xs">
                    {COMPANY.contacts.map((contact) => (
                        <div key={contact.label} className="flex justify-between gap-4">
                            <dt className="text-ink-muted">{contact.label}</dt>
                            <dd className="text-right tabular-nums text-ink">{contact.value}</dd>
                        </div>
                    ))}
                </dl>
            </div>

            <footer className="flex items-end justify-between border-t border-line pt-3">
                <div className="flex gap-2 text-xs text-ink-secondary">
                    <Link
                        href="/products"
                        className="-ml-1 inline-flex min-h-11 items-center px-1 underline-offset-4 hover:text-ink hover:underline"
                    >
                        전체 상품
                    </Link>
                    <Link
                        href="/support"
                        className="inline-flex min-h-11 items-center px-1 underline-offset-4 hover:text-ink hover:underline"
                    >
                        고객센터
                    </Link>
                </div>
                <Barcode />
            </footer>
        </section>
    );
}

// 잡지 앞표지 (방향 A: 전면 화보 + 큰 명조 제호·호 제목 + 전체 폭 흰색 주요 버튼)
export function FrontCoverPage({ onOpen }: { onOpen?: () => void }) {
    return (
        <section className="relative h-full w-full overflow-hidden bg-ink text-on-ink">
            {/* 표지 한 장만 우선 로딩한다 (규칙집 4장 10번) */}
            <Image
                src={ISSUE.coverImage}
                alt={ISSUE.coverAlt}
                fill
                priority
                sizes="(min-aspect-ratio: 1/1) 50vw, 100vw"
                className="origin-top translate-y-[5%] scale-[1.48] object-cover object-top book:scale-[1.36]"
            />

            {/* 상단 사진 경계와 흰 글자 대비 보호 */}
            <div
                aria-hidden="true"
                className="pointer-events-none absolute inset-x-0 top-0 h-28 bg-linear-to-b from-ink via-ink/45 via-45% to-ink/0"
            />
            {/* 하단 제목·부제 대비용 어두운 그라데이션 가림막 (규칙집 6장 3번) */}
            <div
                aria-hidden="true"
                className="pointer-events-none absolute inset-x-0 bottom-0 h-[47%] min-h-[360px] bg-linear-to-b from-ink/0 via-ink/88 via-45% to-ink"
            />

            <div className="relative z-10 flex h-full flex-col justify-between px-5 pb-6 pt-[22px]">
                <div>
                    <p className="pr-28 text-[13px] leading-[18px] text-on-ink">
                        {ISSUE.issueNo} · {ISSUE.season}
                    </p>
                    <h1 className="mt-3.5 select-none text-center font-display text-[clamp(3.25rem,17vw,4.125rem)] font-normal leading-[1.15] text-on-ink book:text-[clamp(3.5rem,5.2vw,4.75rem)]">
                        {ISSUE.masthead}
                    </h1>
                </div>

                <div>
                    <p className="font-display text-[clamp(2.75rem,13.8vw,3.375rem)] font-normal leading-[1.15] text-on-ink book:text-[3.375rem]">
                        {ISSUE.coverHeadline}
                    </p>
                    <p className="mt-3.5 text-[15px] leading-[22px] text-on-ink">
                        {ISSUE.coverSubline}
                    </p>
                    {onOpen ? (
                        <button
                            type="button"
                            onClick={onOpen}
                            className="mt-8 flex h-14 w-full cursor-pointer items-center justify-center bg-on-ink text-base font-medium text-ink transition-opacity hover:opacity-90"
                        >
                            펼쳐 보기
                        </button>
                    ) : (
                        <div
                            aria-hidden="true"
                            className="mt-8 flex h-14 w-full items-center justify-center bg-on-ink text-base font-medium text-ink"
                        >
                            펼쳐 보기
                        </div>
                    )}
                </div>
            </div>
        </section>
    );
}
