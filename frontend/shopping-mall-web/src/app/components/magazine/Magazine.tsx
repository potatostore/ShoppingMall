'use client';

import { useSearchParams } from "next/navigation";
import { useCallback, useEffect, useRef, useState, useSyncExternalStore } from "react";
import BookSpread from "./BookSpread";
import { BOOK_PAGES, ISSUE, SHEET_PAGES, clampPage, toBookPage, type Look } from "./content";
import MagazineMenu from "./MagazineMenu";
import {
    BookTurn,
    SheetTurn,
    TURN_MS,
    constrainGrabPoint,
    getAutoTurnPoint,
    type PageTurnHandle,
    type Point,
    type Turn,
} from "./PageTurn";
import Sheet from "./Sheet";

const BOOK_QUERY = "(min-aspect-ratio: 1/1)";
const WHEEL_THRESHOLD = 18;
const WHEEL_IDLE_MS = 160;
const DRAG_ACTIVATION_PX = 8;

function subscribeBook(onChange: () => void) {
    const query = window.matchMedia(BOOK_QUERY);
    query.addEventListener("change", onChange);
    return () => query.removeEventListener("change", onChange);
}

// React state는 넘김 시작/종료 시 딱 2번만 바뀐다! (프레임 중 리렌더 0회)
type MountedTurn = {
    id: number;
    turn: Turn;
    initialGrab: Point;
    width: number;
    height: number;
};

export default function Magazine({ isLoggedIn, looks }: { isLoggedIn: boolean; looks: Look[] }) {
    const rawParam = useSearchParams().get("page");
    const initialPage = clampPage(rawParam === null ? 0 : Number(rawParam));

    const [page, setPage] = useState<number>(initialPage);
    const isBook = useSyncExternalStore(subscribeBook, () => window.matchMedia(BOOK_QUERY).matches, () => null);
    const [mountedTurn, setMountedTurn] = useState<MountedTurn | null>(null);

    const pageRef = useRef<number>(page);
    const turnRef = useRef<PageTurnHandle>(null);
    const rafRef = useRef<number | null>(null);
    const turnIdRef = useRef<number>(0);

    // 현재 진행 중인 컬의 가변 상태(React 리렌더 없이 rAF/포인터가 직접 읽고 씀)
    const liveRef = useRef<{
        turn: Turn;
        grab: Point;
        width: number;
        height: number;
        mode: "hover" | "drag" | "animating";
    } | null>(null);

    useEffect(() => {
        pageRef.current = page;
    }, [page]);

    const cancelAnimation = useCallback(() => {
        if (rafRef.current !== null) {
            cancelAnimationFrame(rafRef.current);
            rafRef.current = null;
        }
    }, []);

    const syncUrl = useCallback((nextPage: number) => {
        window.history.replaceState(null, "", nextPage === 0 ? "/" : `/?page=${nextPage}`);
    }, []);

    const clearTurn = useCallback(() => {
        cancelAnimation();
        liveRef.current = null;
        setMountedTurn(null);
    }, [cancelAnimation]);

    const mountOrUpdateTurn = useCallback(
        (turn: Turn, grab: Point, width: number, height: number, mode: "hover" | "drag" | "animating") => {
            const prev = liveRef.current;
            const sameTurn =
                prev &&
                prev.turn.book === turn.book &&
                prev.turn.from === turn.from &&
                prev.turn.to === turn.to &&
                prev.turn.dir === turn.dir &&
                prev.turn.cornerY === turn.cornerY &&
                prev.width === width &&
                prev.height === height;

            liveRef.current = { turn, grab, width, height, mode };

            if (sameTurn) {
                turnRef.current?.applyGrab(grab);
            } else {
                const id = ++turnIdRef.current;
                setMountedTurn({ id, turn, initialGrab: grab, width, height });
            }
        },
        []
    );

    // 현재 grab 위치에서 목표점까지 Zero-Rerender rAF 보간
    const animatePointTo = useCallback(
        (
            turn: Turn,
            startPoint: Point,
            targetPoint: Point,
            commitOnEnd: boolean,
            durationMs: number
        ) => {
            cancelAnimation();
            const width = window.innerWidth;
            const height = window.innerHeight;
            mountOrUpdateTurn(turn, startPoint, width, height, "animating");

            // 첫 rAF 콜백 시점에 startTime을 기록해 마운트 지연으로 인한 첫 프레임 튐 방지
            let startTime: number | null = null;

            const step = (now: number) => {
                if (startTime === null) startTime = now;
                const raw = Math.min(1, (now - startTime) / durationMs);
                const eased = 1 - Math.pow(1 - raw, 4);
                const rawPt = {
                    x: startPoint.x + (targetPoint.x - startPoint.x) * eased,
                    y: startPoint.y + (targetPoint.y - startPoint.y) * eased,
                };
                const grab = constrainGrabPoint(
                    rawPt,
                    width,
                    height,
                    turn.book ? turn.dir : 1,
                    turn.book,
                    turn.cornerY
                );

                if (liveRef.current) liveRef.current.grab = grab;
                turnRef.current?.applyGrab(grab);

                if (raw < 1) {
                    rafRef.current = requestAnimationFrame(step);
                    return;
                }

                rafRef.current = null;
                liveRef.current = null;
                if (commitOnEnd) {
                    pageRef.current = turn.to;
                    setPage(turn.to);
                    syncUrl(turn.to);
                }
                setMountedTurn(null);
            };

            rafRef.current = requestAnimationFrame(step);
        },
        [cancelAnimation, mountOrUpdateTurn, syncUrl]
    );

    // 자동 넘김: 마운트 완료 후 첫 rAF부터 0 → 1까지 끊김 없이 실행, 완료 후 새 페이지 커밋
    const animateAutoTurn = useCallback(
        (turn: Turn, startFrom?: Point) => {
            cancelAnimation();
            const width = window.innerWidth;
            const height = window.innerHeight;

            if (startFrom) {
                const endX = turn.book
                    ? turn.dir === 1
                        ? 0
                        : width
                    : turn.dir === 1
                      ? -width
                      : width;
                const endY = turn.cornerY === "bottom" ? height : 0;
                const distRatio = Math.min(1, Math.hypot(endX - startFrom.x, endY - startFrom.y) / width);
                animatePointTo(
                    turn,
                    startFrom,
                    { x: endX, y: endY },
                    true,
                    Math.max(280, Math.round(TURN_MS * distRatio))
                );
                return;
            }

            const firstGrab = getAutoTurnPoint(0, width, height, turn.dir, turn.book, turn.cornerY);
            mountOrUpdateTurn(turn, firstGrab, width, height, "animating");

            let startTime: number | null = null;
            const step = (now: number) => {
                if (startTime === null) startTime = now;
                const raw = Math.min(1, (now - startTime) / TURN_MS);
                const grab = getAutoTurnPoint(raw, width, height, turn.dir, turn.book, turn.cornerY);

                if (liveRef.current) liveRef.current.grab = grab;
                turnRef.current?.applyGrab(grab);

                if (raw < 1) {
                    rafRef.current = requestAnimationFrame(step);
                    return;
                }

                rafRef.current = null;
                liveRef.current = null;
                pageRef.current = turn.to;
                setPage(turn.to);
                syncUrl(turn.to);
                setMountedTurn(null);
            };

            rafRef.current = requestAnimationFrame(step);
        },
        [animatePointTo, cancelAnimation, mountOrUpdateTurn, syncUrl]
    );

    const goToPage = useCallback(
        (target: number, cornerY: "top" | "bottom" = "bottom") => {
            const book = window.matchMedia(BOOK_QUERY).matches;
            const cur = liveRef.current;
            const current = cur && cur.mode === "animating" ? cur.turn.to : pageRef.current;
            const from = book ? toBookPage(current) : current;
            const to = book ? toBookPage(target) : target;
            if (to === from) return;

            const hoverSeed = cur && cur.mode === "hover" && cur.turn.to === to ? cur.grab : undefined;

            if (cur && cur.mode === "animating") {
                cancelAnimation();
                pageRef.current = from;
                setPage(from);
                syncUrl(from);
            }

            if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
                pageRef.current = to;
                setPage(to);
                syncUrl(to);
                return;
            }

            const pages: readonly number[] = book ? BOOK_PAGES : SHEET_PAGES;
            const dir: 1 | -1 = pages.indexOf(to) >= pages.indexOf(from) ? 1 : -1;
            const turn: Turn = { book, from, to, dir, cornerY };

            animateAutoTurn(turn, hoverSeed);
        },
        [animateAutoTurn, cancelAnimation, syncUrl]
    );

    const turnPage = useCallback(
        (delta: 1 | -1, cornerY: "top" | "bottom" = "bottom") => {
            const book = window.matchMedia(BOOK_QUERY).matches;
            const pages: readonly number[] = book ? BOOK_PAGES : SHEET_PAGES;
            const cur = liveRef.current;
            const current = cur && cur.mode === "animating" ? cur.turn.to : pageRef.current;
            const from = book ? toBookPage(current) : current;
            const to = pages[pages.indexOf(from) + delta];
            if (to === undefined) return;

            goToPage(to, cornerY);
        },
        [goToPage]
    );

    // 모서리 마우스 호버 시 실제 대각선 종이 귀퉁이 살짝 들림
    const startHoverPeel = useCallback(
        (side: "left" | "right", clientY: number) => {
            if (liveRef.current && liveRef.current.mode !== "hover") return;
            // 동작 줄이기 설정이면 모서리 들림 효과도 끈다 (규칙집 7장 4번)
            if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
            const book = window.matchMedia(BOOK_QUERY).matches;
            if (!book) return;

            const dir: 1 | -1 = side === "right" ? 1 : -1;
            const from = toBookPage(pageRef.current);
            const to = BOOK_PAGES[BOOK_PAGES.indexOf(from as (typeof BOOK_PAGES)[number]) + dir];
            if (to === undefined) return;

            const width = window.innerWidth;
            const height = window.innerHeight;
            const cornerY: "top" | "bottom" = clientY < height * 0.45 ? "top" : "bottom";
            const turn: Turn = { book: true, from, to, dir, cornerY };

            const targetX = dir === 1 ? width - Math.min(104, width * 0.075) : Math.min(104, width * 0.075);
            const targetY =
                cornerY === "bottom" ? height - Math.min(80, height * 0.095) : Math.min(80, height * 0.095);
            const goal = constrainGrabPoint({ x: targetX, y: targetY }, width, height, dir, true, cornerY);

            const startPt =
                liveRef.current?.mode === "hover" && liveRef.current.turn.dir === dir
                    ? liveRef.current.grab
                    : { x: dir === 1 ? width - 2 : 2, y: cornerY === "bottom" ? height - 2 : 2 };

            cancelAnimation();
            mountOrUpdateTurn(turn, startPt, width, height, "hover");

            let startTime: number | null = null;
            const dur = 190;
            const step = (now: number) => {
                if (startTime === null) startTime = now;
                const raw = Math.min(1, (now - startTime) / dur);
                const eased = 1 - Math.pow(1 - raw, 3);
                const pt = constrainGrabPoint(
                    {
                        x: startPt.x + (goal.x - startPt.x) * eased,
                        y: startPt.y + (goal.y - startPt.y) * eased,
                    },
                    width,
                    height,
                    dir,
                    true,
                    cornerY
                );
                if (liveRef.current) liveRef.current.grab = pt;
                turnRef.current?.applyGrab(pt);

                if (raw < 1) {
                    rafRef.current = requestAnimationFrame(step);
                } else {
                    rafRef.current = null;
                }
            };
            rafRef.current = requestAnimationFrame(step);
        },
        [cancelAnimation, mountOrUpdateTurn]
    );

    const endHoverPeel = useCallback(() => {
        const cur = liveRef.current;
        if (!cur || cur.mode !== "hover") return;
        const originX = cur.turn.dir === 1 ? cur.width - 1 : 1;
        const originY = cur.turn.cornerY === "bottom" ? cur.height - 1 : 1;
        animatePointTo(cur.turn, cur.grab, { x: originX, y: originY }, false, 170);
    }, [animatePointTo]);

    useEffect(() => {
        return () => clearTurn();
    }, [clearTurn]);

    // 모든 화보 이미지를 GPU 텍스처까지 사전 디코딩해 첫 넘김 시 이미지 디코딩 지연 제거
    useEffect(() => {
        const srcs = [ISSUE.coverImage, ...looks.map((look) => look.image)];
        srcs.forEach((src) => {
            const img = new window.Image();
            img.src = src;
            img.decode?.().catch(() => {});
        });
    }, [looks]);

    // 휠 + 키보드 + 실시간 Zero-Rerender 대각선 포인터 드래그
    useEffect(() => {
        let wheelReady = true;
        let idleTimer: ReturnType<typeof setTimeout> | undefined;

        let pointerId: number | null = null;
        let startX = 0;
        let startY = 0;
        let lastX = 0;
        let lastTime = 0;
        let velocityX = 0;
        let dragTurn: Turn | null = null;
        let dragLockedVertical = false;

        const isInteractiveTarget = (target: EventTarget | null) => {
            if (!(target instanceof Element)) return false;
            return Boolean(target.closest("a, button:not([data-edge-turn]), input, select, textarea, nav"));
        };

        const handleWheel = (e: WheelEvent) => {
            clearTimeout(idleTimer);
            idleTimer = setTimeout(() => {
                wheelReady = true;
            }, WHEEL_IDLE_MS);

            const delta = Math.abs(e.deltaY) >= Math.abs(e.deltaX) ? e.deltaY : e.deltaX;
            if (!wheelReady || Math.abs(delta) < WHEEL_THRESHOLD) return;

            wheelReady = false;
            turnPage(delta > 0 ? 1 : -1);
        };

        const handleKeyDown = (e: KeyboardEvent) => {
            if (e.key === "ArrowRight") turnPage(1);
            if (e.key === "ArrowLeft") turnPage(-1);
        };

        const handlePointerDown = (e: PointerEvent) => {
            if (e.button !== 0 && e.pointerType === "mouse") return;
            if (isInteractiveTarget(e.target)) return;
            if (liveRef.current && liveRef.current.mode === "animating") return;

            pointerId = e.pointerId;
            startX = e.clientX;
            startY = e.clientY;
            lastX = e.clientX;
            lastTime = performance.now();
            velocityX = 0;
            dragTurn = null;
            dragLockedVertical = false;
        };

        const handlePointerMove = (e: PointerEvent) => {
            if (pointerId === null || e.pointerId !== pointerId || dragLockedVertical) return;

            const dx = e.clientX - startX;
            const dy = e.clientY - startY;
            const width = window.innerWidth;
            const height = window.innerHeight;

            if (!dragTurn) {
                if (Math.abs(dy) > Math.abs(dx) * 1.4 && Math.abs(dy) > DRAG_ACTIVATION_PX * 1.5) {
                    dragLockedVertical = true;
                    return;
                }
                if (Math.abs(dx) < DRAG_ACTIVATION_PX) return;

                cancelAnimation();
                const dir: 1 | -1 = dx < 0 ? 1 : -1;
                const book = window.matchMedia(BOOK_QUERY).matches;
                const pages: readonly number[] = book ? BOOK_PAGES : SHEET_PAGES;
                const from = book ? toBookPage(pageRef.current) : pageRef.current;
                const to = pages[pages.indexOf(from) + dir];
                if (to === undefined) {
                    pointerId = null;
                    return;
                }
                const cornerY: "top" | "bottom" = startY < height * 0.45 ? "top" : "bottom";
                dragTurn = { book, from, to, dir, cornerY };
            }

            const now = performance.now();
            const dt = Math.max(1, now - lastTime);
            velocityX = (e.clientX - lastX) / dt;
            lastX = e.clientX;
            lastTime = now;

            const rawX = dragTurn.book
                ? dragTurn.dir === 1
                    ? width + dx
                    : dx
                : dragTurn.dir === 1
                  ? width + dx * 1.85
                  : -width + dx * 1.85;

            const baseY = dragTurn.cornerY === "bottom" ? height : 0;
            const naturalLift =
                Math.min(1, Math.abs(dx) / (width * 0.45)) *
                height *
                0.14 *
                (dragTurn.cornerY === "bottom" ? -1 : 1);
            const rawY = Math.min(height - 4, Math.max(4, baseY + naturalLift + dy * 0.85));

            const grab = constrainGrabPoint(
                { x: rawX, y: rawY },
                width,
                height,
                dragTurn.book ? dragTurn.dir : 1,
                dragTurn.book,
                dragTurn.cornerY
            );

            mountOrUpdateTurn(dragTurn, grab, width, height, "drag");
        };

        const finishDrag = () => {
            if (pointerId === null) return;
            pointerId = null;

            const cur = liveRef.current;
            if (!dragTurn || !cur || cur.mode !== "drag") {
                dragTurn = null;
                return;
            }

            const { turn, grab, width, height } = cur;
            const flickComplete = turn.dir === 1 ? velocityX < -0.35 : velocityX > 0.35;
            const pastThreshold = turn.book
                ? turn.dir === 1
                    ? grab.x < width * 0.65
                    : grab.x > width * 0.35
                : turn.dir === 1
                  ? grab.x < width * 0.45
                  : grab.x > -width * 0.45;

            const complete = flickComplete || pastThreshold;
            const targetY = turn.cornerY === "bottom" ? height : 0;
            const targetX = turn.book
                ? complete
                    ? turn.dir === 1
                        ? 0
                        : width
                    : turn.dir === 1
                      ? width - 1
                      : 1
                : complete
                  ? turn.dir === 1
                      ? -width
                      : width
                  : turn.dir === 1
                    ? width - 1
                    : -width + 1;

            const remaining = Math.hypot(targetX - grab.x, targetY - grab.y);
            const speedBoost = Math.min(1.6, 1 + Math.abs(velocityX) * 0.5);
            const duration = Math.max(
                220,
                Math.min(500, Math.round(((remaining / width) * 480) / speedBoost))
            );

            dragTurn = null;
            animatePointTo(turn, grab, { x: targetX, y: targetY }, complete, duration);
        };

        window.addEventListener("wheel", handleWheel, { passive: true });
        window.addEventListener("keydown", handleKeyDown);
        window.addEventListener("pointerdown", handlePointerDown);
        window.addEventListener("pointermove", handlePointerMove);
        window.addEventListener("pointerup", finishDrag);
        window.addEventListener("pointercancel", finishDrag);
        return () => {
            clearTimeout(idleTimer);
            window.removeEventListener("wheel", handleWheel);
            window.removeEventListener("keydown", handleKeyDown);
            window.removeEventListener("pointerdown", handlePointerDown);
            window.removeEventListener("pointermove", handlePointerMove);
            window.removeEventListener("pointerup", finishDrag);
            window.removeEventListener("pointercancel", finishDrag);
        };
    }, [animatePointTo, cancelAnimation, mountOrUpdateTurn, turnPage]);

    const bookPage = toBookPage(page);
    const bookIndex = (BOOK_PAGES as readonly number[]).indexOf(bookPage);
    const sheetIndex = (SHEET_PAGES as readonly number[]).indexOf(page);
    const turning = mountedTurn !== null;
    // 화면에 보이는 쪽 번호와 화면 낭독기 알림 (규칙집 6장 10번, 7장 3번)
    const pageLabel =
        isBook === true
            ? `${bookIndex + 1} / ${BOOK_PAGES.length}`
            : isBook === false
              ? `${sheetIndex + 1} / ${SHEET_PAGES.length}`
              : null;
    const topRightDark =
        isBook === true
            ? bookPage === 0 || (bookPage >= 4 && looks[bookPage - 3]?.theme === "dark")
            : isBook === false
              ? page === 0 || (page >= 4 && looks[page - 4]?.theme === "dark")
              : page === 0;

    return (
        <main className="magazine-root fixed inset-0 select-none overflow-hidden break-keep bg-ink [touch-action:pinch-zoom]">
            <p className="sr-only" aria-live="polite">
                {pageLabel ? `전체 ${pageLabel.split(" / ")[1]}쪽 중 ${pageLabel.split(" / ")[0]}쪽` : ""}
            </p>
            <MagazineMenu
                pageLabel={pageLabel}
                dark={topRightDark}
                isLoggedIn={isLoggedIn}
                showIndexButton={page !== 0 && page !== 2}
                onJumpIndex={() => goToPage(2)}
                onJumpCover={() => goToPage(0)}
            />

            {isBook !== false && (
                <div className={`relative h-full ${isBook === null ? "hidden book:block" : ""}`}>
                    {/* 넘김 진행 중에는 뒤에 깔린 정지 펼침면을 숨겨 중복 합성 및 겹침 원천 차단 */}
                    <div className={`absolute inset-0 ${turning && mountedTurn.turn.book ? "invisible" : ""}`}>
                        <BookSpread
                            page={bookPage}
                            looks={looks}
                            isLoggedIn={isLoggedIn}
                            onJump={goToPage}
                            paused={turning}
                        />
                    </div>
                    {mountedTurn?.turn.book && (
                        <BookTurn
                            key={mountedTurn.id}
                            ref={turnRef}
                            turn={mountedTurn.turn}
                            initialGrab={mountedTurn.initialGrab}
                            width={mountedTurn.width}
                            height={mountedTurn.height}
                            looks={looks}
                            isLoggedIn={isLoggedIn}
                        />
                    )}
                    {bookIndex > 0 && (
                        <button
                            type="button"
                            data-edge-turn
                            aria-label="이전 쪽"
                            onMouseEnter={(e) => startHoverPeel("left", e.clientY)}
                            onMouseLeave={endHoverPeel}
                            onClick={(e) => turnPage(-1, e.clientY < window.innerHeight * 0.45 ? "top" : "bottom")}
                            className="absolute inset-y-0 left-0 z-20 w-14 cursor-pointer"
                        />
                    )}
                    {bookIndex < BOOK_PAGES.length - 1 && (
                        <button
                            type="button"
                            data-edge-turn
                            aria-label="다음 쪽"
                            onMouseEnter={(e) => startHoverPeel("right", e.clientY)}
                            onMouseLeave={endHoverPeel}
                            onClick={(e) => turnPage(1, e.clientY < window.innerHeight * 0.45 ? "top" : "bottom")}
                            className={`absolute right-0 top-16 z-20 w-14 cursor-pointer ${
                                bookIndex === 0 ? "bottom-24" : "bottom-0"
                            }`}
                        />
                    )}
                </div>
            )}

            {isBook !== true && (
                <div className={`relative h-full ${isBook === null ? "book:hidden" : ""}`}>
                    <div className={`absolute inset-0 ${turning && !mountedTurn.turn.book ? "invisible" : ""}`}>
                        <Sheet
                            page={page}
                            looks={looks}
                            isLoggedIn={isLoggedIn}
                            onJump={goToPage}
                            paused={turning}
                        />
                    </div>
                    {mountedTurn && !mountedTurn.turn.book && (
                        <SheetTurn
                            key={mountedTurn.id}
                            ref={turnRef}
                            turn={mountedTurn.turn}
                            initialGrab={mountedTurn.initialGrab}
                            width={mountedTurn.width}
                            height={mountedTurn.height}
                            looks={looks}
                            isLoggedIn={isLoggedIn}
                        />
                    )}
                    {/* 세로 화면(표지 제외)은 넘길 수 있다는 것이 보이도록 화살표를 표시한다 */}
                    {sheetIndex > 0 && (
                        <button
                            type="button"
                            data-edge-turn
                            aria-label="이전 쪽"
                            onClick={() => turnPage(-1)}
                            className="absolute left-0 top-1/2 z-20 flex h-14 w-11 -translate-y-1/2 cursor-pointer items-center justify-start"
                        >
                            <span
                                aria-hidden="true"
                                className="flex h-11 w-6 items-center justify-center border border-l-0 border-line bg-background/85 text-base text-ink"
                            >
                                ‹
                            </span>
                        </button>
                    )}
                    {sheetIndex > 0 && sheetIndex < SHEET_PAGES.length - 1 && (
                        <button
                            type="button"
                            data-edge-turn
                            aria-label="다음 쪽"
                            onClick={() => turnPage(1)}
                            className="absolute right-0 top-1/2 z-20 flex h-14 w-11 -translate-y-1/2 cursor-pointer items-center justify-end"
                        >
                            <span
                                aria-hidden="true"
                                className="flex h-11 w-6 items-center justify-center border border-r-0 border-line bg-background/85 text-base text-ink"
                            >
                                ›
                            </span>
                        </button>
                    )}
                </div>
            )}
        </main>
    );
}
