'use client';

import Link from "next/link";
import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { ISSUE, MODEL_SPAN, type Look } from "./content";
import Photo from "./Photo";

const useIsomorphicLayoutEffect = typeof window !== "undefined" ? useLayoutEffect : useEffect;

type MemoBox = { top: number; left: number; width: number };
type Wire = { x1: number; y1: number; x2: number; y2: number };
// band: 세로 화면처럼 모델 옆 여백이 모자랄 때 메모를 모으는 아래쪽 띠의 시작 높이
type Layout = { memos: Record<string, MemoBox>; wires: Record<string, Wire>; band: number | null };

const MIN_SIDE_WIDTH = 72;
const MAX_MEMO_WIDTH = 148;
const EDGE = 18;
const GAP = 10;
const STACK = 16;
const TOP = 60;
const BOTTOM = 64;
const NAME_LINE = 18;

export default function LookPage({
    look,
    isLast = false,
    staticMode = false,
    paused = false,
}: {
    look: Look;
    isLast?: boolean;
    // 책장 넘김 도중 레이어: 실금/메모 측정 및 렌더를 생략해 리플로우 0회 & 회전 중 글자 겹침 방지
    staticMode?: boolean;
    // 현재 넘김 애니메이션 진행 중일 때 true -> 안착 후 부드럽게 실금/메모 표시
    paused?: boolean;
}) {
    const [activeId, setActiveId] = useState<string | null>(null);
    const [layout, setLayout] = useState<Layout | null>(null);
    const rootRef = useRef<HTMLDivElement>(null);
    const dark = look.theme === "dark";
    const hideOverlays = staticMode || paused;

    const hoverProps = (id: string) =>
        hideOverlays
            ? {}
            : {
                  onMouseEnter: () => setActiveId(id),
                  onMouseLeave: () => setActiveId(null),
                  onFocus: () => setActiveId(id),
                  onBlur: () => setActiveId(null),
              };

    useIsomorphicLayoutEffect(() => {
        if (hideOverlays) return;

        const root = rootRef.current;
        if (!root) return;

        const measure = () => {
            const page = root.getBoundingClientRect();
            const region = root.querySelector<HTMLElement>("[data-region]")?.getBoundingClientRect();
            if (!page.width || !page.height || !region?.width) return;

            const span = look.span ?? MODEL_SPAN;
            const modelLeft = region.left - page.left + region.width * span.left;
            const modelRight = region.left - page.left + region.width * span.right;
            const leftSpace = modelLeft - EDGE - GAP;
            const rightSpace = page.width - modelRight - EDGE - GAP;
            const below = Math.min(leftSpace, rightSpace) < MIN_SIDE_WIDTH;

            const memos: Record<string, MemoBox> = {};
            const wires: Record<string, Wire> = {};
            const groups: Record<
                "left" | "right",
                { id: string; dotX: number; dotY: number; height: number; left: number; width: number }[]
            > = { left: [], right: [] };

            for (const item of look.items) {
                const dot = root.querySelector<HTMLElement>(`[data-dot="${item.id}"]`);
                const memo = root.querySelector<HTMLElement>(`[data-memo="${item.id}"]`);
                if (!dot || !memo) continue;

                const dotRect = dot.getBoundingClientRect();
                const dotX = dotRect.left + dotRect.width / 2 - page.left;
                const dotY = dotRect.top + dotRect.height / 2 - page.top;

                let width: number;
                let left: number;
                if (below) {
                    width = Math.min(MAX_MEMO_WIDTH, (page.width - EDGE * 2 - GAP) / 2);
                    left = item.side === "left" ? EDGE : page.width - EDGE - width;
                } else if (item.side === "left") {
                    width = Math.min(MAX_MEMO_WIDTH, leftSpace);
                    left = Math.max(EDGE, modelLeft - GAP - width);
                } else {
                    width = Math.min(MAX_MEMO_WIDTH, rightSpace);
                    left = Math.min(page.width - EDGE - width, modelRight + GAP);
                }

                memo.style.width = `${width}px`;
                const height = memo.offsetHeight;
                groups[item.side].push({ id: item.id, dotX, dotY, height, left, width });
            }

            const pageHeight = page.height;
            let band: number | null = null;
            for (const side of ["left", "right"] as const) {
                const entries = groups[side].sort((a, b) => a.dotY - b.dotY);
                if (entries.length === 0) continue;

                // 여백이 모자라면 메모를 모델 몸 위가 아니라 화면 아래쪽 띠에 아래부터 쌓는다 (규칙집 6장 6번)
                const stackHeight =
                    entries.reduce((sum, entry) => sum + entry.height, 0) + STACK * (entries.length - 1);
                const minTop = below ? Math.max(TOP, pageHeight - BOTTOM - stackHeight) : TOP;
                const tops = entries.map((entry) => Math.max(minTop, entry.dotY - NAME_LINE / 2));

                for (let index = 1; index < entries.length; index++) {
                    tops[index] = Math.max(tops[index], tops[index - 1] + entries[index - 1].height + STACK);
                }
                for (let index = entries.length - 1; index >= 0; index--) {
                    const ceiling = index === entries.length - 1 ? pageHeight - BOTTOM : tops[index + 1] - STACK;
                    tops[index] = Math.max(minTop, Math.min(tops[index], ceiling - entries[index].height));
                }

                if (below) band = Math.min(band ?? tops[0], tops[0]);

                entries.forEach((entry, index) => {
                    const { left, width, dotX, dotY } = entry;
                    const top = tops[index];
                    memos[entry.id] = { top, left, width };

                    if (below) {
                        const x1 = Math.min(Math.max(dotX, left + 4), left + width - 4);
                        wires[entry.id] = { x1, y1: top - 3, x2: dotX, y2: dotY };
                    } else {
                        const x1 = side === "left" ? left + width + 4 : left - 4;
                        wires[entry.id] = { x1, y1: top + NAME_LINE / 2, x2: dotX, y2: dotY };
                    }
                });
            }

            setLayout({ memos, wires, band });
        };

        measure();

        const observer = new ResizeObserver(measure);
        observer.observe(root);
        document.fonts?.ready.then(measure);
        return () => observer.disconnect();
    }, [look, hideOverlays]);

    return (
        <div
            ref={rootRef}
            className={`relative h-full w-full overflow-hidden ${dark ? "bg-ink text-on-ink" : "bg-surface text-ink"}`}
        >
            <header
                className={`pointer-events-none absolute inset-x-0 top-0 z-10 flex items-center justify-between gap-3 whitespace-nowrap px-6 py-4 text-[11px] ${
                    dark ? "text-on-ink/75" : "text-ink-muted"
                }`}
            >
                <span>
                    {ISSUE.masthead} · 화보 <span className="tabular-nums">{look.number}</span>
                </span>
                <span className="hidden pr-44 book:inline">{look.kicker}</span>
            </header>

            <Photo src={look.image} alt={look.alt} dark={dark}>
                {!hideOverlays &&
                    look.items.map((item) => (
                        <Link
                            key={item.id}
                            href={`/products/${item.productId}`}
                            data-dot={item.id}
                            aria-label={`${item.name} 상세 보기`}
                            {...hoverProps(item.id)}
                            style={{ left: `${item.x}%`, top: `${item.y}%` }}
                            className="absolute z-10 -ml-[22px] -mt-[22px] flex h-11 w-11 items-center justify-center transition-opacity duration-200"
                        >
                            {/* 보이는 점은 작게, 누르는 영역은 44px (규칙집 7장 1번) */}
                            <span
                                className={`h-[5px] w-[5px] rounded-full transition-transform ${
                                    dark ? "bg-on-ink ring-1 ring-ink/70" : "bg-ink ring-1 ring-on-ink/85"
                                } ${activeId === item.id ? "scale-150" : ""}`}
                            />
                        </Link>
                    ))}
            </Photo>

            {!hideOverlays && layout?.band != null && (
                <div
                    aria-hidden="true"
                    style={{ top: layout.band - 14 }}
                    className={`pointer-events-none absolute inset-x-0 bottom-0 z-[4] border-t ${
                        dark ? "border-on-ink/20 bg-ink/80" : "border-line bg-background/90"
                    }`}
                />
            )}

            {!hideOverlays && layout && (
                <svg
                    aria-hidden="true"
                    className="pointer-events-none absolute inset-0 z-[5] h-full w-full transition-opacity duration-200"
                >
                    {look.items.map((item) => {
                        const wire = layout.wires[item.id];
                        if (!wire) return null;
                        const active = activeId === item.id;
                        return (
                            <g key={item.id} fill="none" opacity={active ? 1 : 0.65}>
                                <line
                                    {...wire}
                                    stroke={dark ? "var(--ink)" : "var(--bg)"}
                                    strokeOpacity={0.55}
                                    strokeWidth={1.6}
                                />
                                <line
                                    {...wire}
                                    stroke={dark ? "var(--bg)" : "var(--ink)"}
                                    strokeWidth={active ? 1 : 0.65}
                                />
                            </g>
                        );
                    })}
                </svg>
            )}

            {!hideOverlays &&
                look.items.map((item) => {
                    const box = layout?.memos[item.id];
                    const active = activeId === item.id;
                    return (
                        <Link
                            key={item.id}
                            href={`/products/${item.productId}`}
                            data-memo={item.id}
                            {...hoverProps(item.id)}
                            style={box ? { top: box.top, left: box.left, width: box.width } : undefined}
                            className={`absolute z-10 block transition-opacity duration-200 ${
                                dark ? "text-on-ink" : "text-ink"
                            } ${item.side === "left" ? "text-right" : "text-left"} ${
                                box ? "opacity-100" : "invisible opacity-0"
                            }`}
                        >
                            <span className="inline-block max-w-full">
                                <span
                                    className={`block text-xs font-semibold leading-[18px] tracking-tight sm:text-[13px] ${
                                        active ? "underline decoration-1 underline-offset-[3px]" : ""
                                    }`}
                                >
                                    {item.name}
                                </span>
                                <span
                                    className={`block text-xs leading-4 tabular-nums ${
                                        dark ? "text-on-ink/80" : "text-ink-secondary"
                                    }`}
                                >
                                    {item.price.toLocaleString("ko-KR")}원
                                </span>
                            </span>
                        </Link>
                    );
                })}

            <footer
                className={`pointer-events-none absolute inset-x-0 bottom-0 z-10 flex items-center justify-between px-6 py-2 text-[11px] ${
                    dark ? "text-on-ink/75" : "text-ink-muted"
                }`}
            >
                <span className="flex min-h-11 items-center gap-3">
                    <span className={`tabular-nums ${dark ? "text-on-ink" : "text-ink"}`}>{look.folio}</span>
                    <span className="hidden font-display text-xs sm:inline">{look.title}</span>
                </span>
                {isLast ? (
                    <Link
                        href="/products"
                        className={`pointer-events-auto inline-flex min-h-11 items-center text-xs underline underline-offset-4 transition-opacity hover:opacity-65 ${
                            dark ? "text-on-ink" : "text-ink"
                        }`}
                    >
                        전체 상품 보기 →
                    </Link>
                ) : (
                    <span>{ISSUE.issueNo}</span>
                )}
            </footer>
        </div>
    );
}
