import Image from "next/image";
import Link from "next/link";
import { ISSUE, type Look } from "./content";

const LOOK_TARGETS = [4, 5, 6, 7];

// 목차 (2쪽)
export function IndexPage({
    looks,
    isLoggedIn,
    onJump,
}: {
    looks: Look[];
    isLoggedIn: boolean;
    onJump?: (page: number) => void;
}) {
    const itemCount = looks.reduce((sum, look) => sum + look.items.length, 0);

    const shopLinks = [
        { href: "/products", label: "전체 상품" },
        { href: "/cart", label: "장바구니" },
        ...(isLoggedIn
            ? [
                  { href: "/likes", label: "찜한 상품" },
                  { href: "/orders", label: "주문 내역" },
              ]
            : []),
        { href: "/support", label: "고객센터" },
        isLoggedIn ? { href: "/profile", label: "내 정보" } : { href: "/login", label: "로그인" },
    ];

    return (
        <section className="flex h-full w-full flex-col justify-between bg-background p-7 text-ink sm:p-10 lg:p-12">
            <header className="flex items-center justify-between border-b border-line pb-3 text-[11px] text-ink-muted">
                <span>{ISSUE.masthead}</span>
                <span className="pr-44 book:pr-0">{ISSUE.issueNo}</span>
            </header>

            <div className="my-auto py-6">
                <div className="flex items-baseline justify-between border-b border-line-strong pb-3">
                    <h2 className="font-display text-4xl font-bold text-ink sm:text-5xl">목차</h2>
                    <span className="text-xs text-ink-muted">
                        화보 {looks.length}편 · 옷 {itemCount}벌
                    </span>
                </div>

                <ol className="divide-y divide-line">
                    {looks.map((look, idx) => (
                        <li key={look.number}>
                            <button
                                type="button"
                                onClick={() => onJump?.(LOOK_TARGETS[idx] ?? 4)}
                                className="group grid w-full cursor-pointer grid-cols-[2.75rem_1fr_auto] items-baseline gap-3 py-4 text-left transition-colors hover:bg-surface sm:px-2"
                            >
                                <span className="font-display text-2xl font-bold tabular-nums text-ink sm:text-3xl">
                                    {look.number}
                                </span>
                                <span className="min-w-0">
                                    <span className="block text-xs text-ink-muted">{look.kicker}</span>
                                    <span className="mt-0.5 block truncate font-display text-base font-bold text-ink underline-offset-4 group-hover:underline sm:text-lg">
                                        {look.title}
                                    </span>
                                    <span className="mt-0.5 block truncate text-xs text-ink-secondary">
                                        {look.subtitle}
                                    </span>
                                </span>
                                <span className="shrink-0 text-xs tabular-nums text-ink-muted group-hover:text-ink">
                                    {look.folio}쪽
                                </span>
                            </button>
                        </li>
                    ))}
                </ol>

                <div className="mt-7 border-t border-line-strong pt-4">
                    <p className="text-xs text-ink-muted">바로 가기</p>
                    <div className="mt-2 grid grid-cols-2 gap-x-6 sm:grid-cols-3">
                        {shopLinks.map((link) => (
                            <Link
                                key={link.href}
                                href={link.href}
                                className="flex min-h-11 items-center border-b border-line text-sm font-medium text-ink transition-colors hover:border-line-strong"
                            >
                                {link.label}
                            </Link>
                        ))}
                    </div>
                </div>
            </div>

            <footer className="flex items-center justify-between border-t border-line pt-3 text-[11px] text-ink-muted">
                <span className="tabular-nums">02</span>
                <span>목차</span>
            </footer>
        </section>
    );
}

// 편집자의 글과 화보 미리 보기 (3쪽)
export function EditorialNotePage({
    looks,
    onJump,
}: {
    looks: Look[];
    onJump?: (page: number) => void;
}) {
    return (
        <section className="flex h-full w-full flex-col justify-between bg-surface p-7 text-ink sm:p-10 lg:p-12">
            <header className="flex items-center justify-between border-b border-line pb-3 text-[11px] text-ink-muted">
                <span>{ISSUE.season}</span>
                <span className="pr-44">편집자의 글</span>
            </header>

            <div className="my-auto flex flex-col justify-between gap-8 py-6">
                <div className="grid gap-6 sm:grid-cols-[auto_1fr] sm:items-end">
                    <p className="font-display text-7xl font-black leading-none tabular-nums text-ink sm:text-8xl">01</p>
                    <div className="max-w-sm">
                        <p className="text-xs text-ink-muted">이번 호를 펴내며</p>
                        <p className="mt-2 font-display text-xl font-bold leading-snug text-ink sm:text-2xl">
                            “{ISSUE.manifestoQuote}”
                        </p>
                        <p className="mt-3 text-sm leading-relaxed text-ink-secondary">{ISSUE.manifestoBody}</p>
                    </div>
                </div>

                <div>
                    <div className="mb-3 flex items-center justify-between text-xs text-ink-muted">
                        <span>화보 미리 보기</span>
                        <span>누르면 그 쪽으로 넘어갑니다</span>
                    </div>
                    <div className="grid grid-cols-4 gap-2.5">
                        {looks.map((look, idx) => (
                            <button
                                key={look.number}
                                type="button"
                                onClick={() => onJump?.(LOOK_TARGETS[idx] ?? 4)}
                                className="group cursor-pointer text-left"
                            >
                                <span
                                    className={`relative block aspect-[3/4] w-full overflow-hidden border border-line transition-colors group-hover:border-ink ${
                                        look.theme === "dark" ? "bg-ink" : "bg-background"
                                    }`}
                                >
                                    <Image
                                        src={look.image}
                                        alt={look.alt}
                                        fill
                                        unoptimized={look.image.endsWith(".svg")}
                                        sizes="(min-aspect-ratio: 1/1) 12vw, 25vw"
                                        className="object-cover object-top transition-transform duration-300 group-hover:scale-105"
                                    />
                                </span>
                                <span className="mt-1.5 flex items-center justify-between text-xs tabular-nums text-ink-secondary group-hover:text-ink">
                                    <span>{look.number}</span>
                                    <span>{look.folio}쪽</span>
                                </span>
                            </button>
                        ))}
                    </div>
                </div>
            </div>

            <footer className="flex items-center justify-between border-t border-line pt-3 text-[11px] text-ink-muted">
                <span>
                    {ISSUE.masthead} · {ISSUE.city}
                </span>
                <span className="tabular-nums">03</span>
            </footer>
        </section>
    );
}
