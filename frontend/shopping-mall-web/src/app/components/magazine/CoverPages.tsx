import Image from "next/image";
import Link from "next/link";
import { COMPANY, ISSUE, LOOKS } from "./content";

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
                    <p className="font-display text-2xl font-bold text-ink">{ISSUE.masthead}</p>
                    <p className="mt-1 text-xs text-ink-muted">
                        {ISSUE.issueNo} · {ISSUE.season}
                    </p>
                </div>
                <span className="pr-44 text-[11px] text-ink-muted book:pr-0">뒤표지</span>
            </header>

            <div className="my-auto max-w-md py-8">
                <p className="text-xs text-ink-muted">발행 정보</p>
                <p className="mt-4 font-display text-3xl font-bold leading-snug text-ink sm:text-4xl">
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

// 잡지 앞표지 (검정 실사 화보 + 큰 흰색 제호 + 표지 문구)
export function FrontCoverPage({ onOpen }: { onOpen?: () => void }) {
    return (
        <section className="relative h-full w-full overflow-hidden bg-ink text-on-ink">
            {/* 표지 한 장만 우선 로딩한다 (규칙집 4장) */}
            <Image
                src={ISSUE.coverImage}
                alt={ISSUE.coverAlt}
                fill
                priority
                sizes="(min-aspect-ratio: 1/1) 50vw, 100vw"
                className="translate-y-[8%] scale-[1.15] object-cover object-top"
            />

            {/* 위·아래 글자를 읽을 수 있게 깔아 두는 어둠 */}
            <div
                aria-hidden="true"
                className="pointer-events-none absolute inset-x-0 top-0 h-52 bg-gradient-to-b from-ink/85 via-ink/35 to-transparent"
            />
            <div
                aria-hidden="true"
                className="pointer-events-none absolute inset-x-0 bottom-0 h-60 bg-gradient-to-t from-ink/90 via-ink/45 to-transparent"
            />

            <div className="relative z-10 flex h-full flex-col justify-between p-6 sm:p-8 lg:p-10">
                <div>
                    <div className="flex items-center justify-between gap-3 border-b border-on-ink/25 pb-2.5 pr-28 text-[11px] text-on-ink/80">
                        <span>{ISSUE.issueNo}</span>
                        <span>{ISSUE.season}</span>
                        <span>{ISSUE.city}</span>
                    </div>

                    <h1 className="mt-3 select-none text-center font-display text-[clamp(3rem,10vw,7rem)] font-black leading-[0.95] text-on-ink">
                        {ISSUE.masthead}
                    </h1>
                </div>

                <div className="my-auto flex items-center justify-between gap-4 py-4">
                    <div className="max-w-[180px] border-l border-on-ink/70 pl-3 sm:max-w-[210px]">
                        <p className="text-xs text-on-ink/75">표지 이야기</p>
                        <p className="mt-1 font-display text-lg font-bold leading-tight text-on-ink sm:text-xl">
                            {ISSUE.coverHeadline}
                        </p>
                        <p className="mt-1.5 text-xs leading-snug text-on-ink/85">{ISSUE.coverSubline}</p>
                    </div>

                    <div className="hidden max-w-[180px] border-r border-on-ink/40 pr-3 text-right sm:block">
                        <p className="text-xs text-on-ink/75">이번 호</p>
                        <ul className="mt-1.5 space-y-1 text-xs text-on-ink/90">
                            {LOOKS.map((look) => (
                                <li key={look.number}>
                                    <span className="tabular-nums">{look.number}</span> · {look.kicker}
                                </li>
                            ))}
                        </ul>
                    </div>
                </div>

                <div className="flex items-end justify-between gap-4 border-t border-on-ink/25 pt-4">
                    <div>
                        <p className="text-xs text-on-ink/75">화보로 고르는 옷</p>
                        <p className="mt-1 font-display text-lg font-bold text-on-ink sm:text-xl">
                            {ISSUE.manifestoQuote}
                        </p>
                    </div>

                    {onOpen && (
                        <button
                            type="button"
                            onClick={onOpen}
                            className="inline-flex h-11 shrink-0 cursor-pointer items-center gap-2 border border-on-ink bg-on-ink px-4 text-sm font-medium text-ink transition-colors hover:bg-transparent hover:text-on-ink"
                        >
                            <span>펼쳐 보기</span>
                            <span aria-hidden>→</span>
                        </button>
                    )}
                </div>
            </div>
        </section>
    );
}
