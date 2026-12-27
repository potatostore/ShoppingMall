'use client';

import { forwardRef, memo, useCallback, useImperativeHandle, useLayoutEffect, useRef } from "react";
import BookSpread from "./BookSpread";
import type { Look } from "./content";
import Sheet from "./Sheet";

export const TURN_MS = 620;

export type Point = { x: number; y: number };

export type Turn = {
    book: boolean;
    from: number;
    to: number;
    dir: 1 | -1;
    cornerY: "top" | "bottom";
};

export type PageTurnHandle = {
    applyGrab: (grab: Point) => void;
};

// 책등 구속 조건: 종이가 책등에서 찢어지지 않도록 포인터 위치를 두 원의 교집합 안에 클램핑
export function constrainGrabPoint(
    raw: Point,
    width: number,
    height: number,
    dir: 1 | -1,
    book: boolean,
    cornerY: "top" | "bottom"
): Point {
    const spineX = book ? width / 2 : 0;
    const pageW = book ? width / 2 : width;
    const cy = cornerY === "bottom" ? height : 0;
    const oy = cornerY === "bottom" ? 0 : height;

    let x = raw.x;
    let y = raw.y;

    const dx1 = x - spineX;
    const dy1 = y - cy;
    const dist1 = Math.hypot(dx1, dy1);
    const maxR1 = pageW - 0.5;
    if (dist1 > maxR1 && dist1 > 0) {
        const s = maxR1 / dist1;
        x = spineX + dx1 * s;
        y = cy + dy1 * s;
    }

    const dx2 = x - spineX;
    const dy2 = y - oy;
    const dist2 = Math.hypot(dx2, dy2);
    const maxR2 = Math.hypot(pageW, height) - 0.5;
    if (dist2 > maxR2 && dist2 > 0) {
        const s = maxR2 / dist2;
        x = spineX + dx2 * s;
        y = oy + dy2 * s;
    }

    const cx = dir === 1 ? width : 0;
    if (Math.hypot(x - cx, y - cy) < 1) {
        x = dir === 1 ? width - 1 : 1;
        y = cornerY === "bottom" ? height - 0.5 : 0.5;
    }

    return { x, y };
}

// 자동 넘김(클릭·휠·키보드) 시 자연스러운 손동작 포물선 궤적
export function getAutoTurnPoint(
    t: number,
    width: number,
    height: number,
    dir: 1 | -1,
    book: boolean,
    cornerY: "top" | "bottom"
): Point {
    // 부드럽게 가속해 길게 감속하며 안착하는 easeInOutCubic
    const eased = t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;

    if (!book) {
        const startX = dir === 1 ? width : -width;
        const endX = dir === 1 ? -width : width;
        const x = startX + (endX - startX) * eased;
        const lift = Math.sin(Math.PI * Math.pow(t, 0.85)) * height * 0.18;
        const y = cornerY === "bottom" ? height - lift : lift;
        return constrainGrabPoint({ x, y }, width, height, 1, false, cornerY);
    }

    const startX = dir === 1 ? width : 0;
    const endX = dir === 1 ? 0 : width;
    const x = startX + (endX - startX) * eased;
    const lift = Math.sin(Math.PI * Math.pow(t, 0.85)) * height * 0.2;
    const y = cornerY === "bottom" ? height - lift : lift;

    return constrainGrabPoint({ x, y }, width, height, dir, true, cornerY);
}

function clipPolygonHalfPlane(
    poly: Point[],
    mx: number,
    my: number,
    nx: number,
    ny: number,
    keepPositive: boolean
): Point[] {
    if (poly.length === 0) return [];
    const sign = keepPositive ? 1 : -1;
    const dist = (p: Point) => ((p.x - mx) * nx + (p.y - my) * ny) * sign;

    const out: Point[] = [];
    for (let i = 0; i < poly.length; i++) {
        const a = poly[i];
        const b = poly[(i + 1) % poly.length];
        const da = dist(a);
        const db = dist(b);
        const inA = da >= -1e-6;
        const inB = db >= -1e-6;

        if (inA && inB) {
            out.push(b);
        } else if (inA && !inB) {
            const ratio = da / (da - db);
            out.push({ x: a.x + (b.x - a.x) * ratio, y: a.y + (b.y - a.y) * ratio });
        } else if (!inA && inB) {
            const ratio = da / (da - db);
            out.push({ x: a.x + (b.x - a.x) * ratio, y: a.y + (b.y - a.y) * ratio });
            out.push(b);
        }
    }
    return out;
}

function reflectPoint(p: Point, mx: number, my: number, nx: number, ny: number): Point {
    const d = (p.x - mx) * nx + (p.y - my) * ny;
    return { x: p.x - 2 * d * nx, y: p.y - 2 * d * ny };
}

function toClipPath(poly: Point[]): string {
    if (poly.length < 3) return "polygon(0 0, 0 0, 0 0)";
    return `polygon(${poly.map((p) => `${p.x.toFixed(2)}px ${p.y.toFixed(2)}px`).join(", ")})`;
}

function computeCurlGeometry(
    grab: Point,
    width: number,
    height: number,
    dir: 1 | -1,
    book: boolean,
    cornerY: "top" | "bottom"
) {
    const spineX = book ? width / 2 : 0;
    const pageW = book ? width / 2 : width;
    const cx = dir === 1 ? width : 0;
    const cy = cornerY === "bottom" ? height : 0;

    const mx = (cx + grab.x) / 2;
    const my = (cy + grab.y) / 2;
    const vx = grab.x - cx;
    const vy = grab.y - cy;
    const len = Math.max(1e-4, Math.hypot(vx, vy));
    const nx = vx / len;
    const ny = vy / len;

    const pageRect: Point[] = book
        ? dir === 1
            ? [
                  { x: spineX, y: 0 },
                  { x: width, y: 0 },
                  { x: width, y: height },
                  { x: spineX, y: height },
              ]
            : [
                  { x: 0, y: 0 },
                  { x: spineX, y: 0 },
                  { x: spineX, y: height },
                  { x: 0, y: height },
              ]
        : [
              { x: 0, y: 0 },
              { x: width, y: 0 },
              { x: width, y: height },
              { x: 0, y: height },
          ];

    const polyKeep = clipPolygonHalfPlane(pageRect, mx, my, nx, ny, true);
    const polyCut = clipPolygonHalfPlane(pageRect, mx, my, nx, ny, false);
    const polyFolded = polyCut.map((p) => reflectPoint(p, mx, my, nx, ny));

    const refX = dir === 1 ? width : spineX;
    const pTop = reflectPoint({ x: refX, y: 0 }, mx, my, nx, ny);
    const pBot = reflectPoint({ x: refX, y: height }, mx, my, nx, ny);
    const alpha = Math.atan2(-(pBot.x - pTop.x), pBot.y - pTop.y);
    const backTransform = `translate3d(${pTop.x.toFixed(2)}px, ${pTop.y.toFixed(2)}px, 0) rotate(${alpha.toFixed(5)}rad)`;

    const foldAngleDeg = (Math.atan2(ny, nx) * 180) / Math.PI;
    const travelRatio = Math.min(1, len / (pageW * 2));
    const curlDepth = Math.sin(Math.PI * travelRatio);

    return {
        keepClip: toClipPath(polyKeep),
        foldedClip: toClipPath(polyFolded),
        backTransform,
        foldX: mx,
        foldY: my,
        foldAngleDeg,
        curlDepth,
    };
}

const BookHalfLayer = memo(function BookHalfLayer({
    page,
    side,
    looks,
    isLoggedIn,
    zIndex,
}: {
    page: number;
    side: "left" | "right";
    looks: Look[];
    isLoggedIn: boolean;
    zIndex: number;
}) {
    return (
        <div
            inert
            className="pointer-events-none absolute inset-y-0 overflow-hidden bg-background"
            style={{ width: "50%", left: side === "left" ? "0%" : "50%", zIndex }}
        >
            <div
                className="absolute inset-y-0"
                style={{ width: "200%", left: side === "left" ? "0%" : "-100%" }}
            >
                <BookSpread page={page} looks={looks} isLoggedIn={isLoggedIn} staticMode />
            </div>
        </div>
    );
});

const BookBackPageContent = memo(function BookBackPageContent({
    page,
    side,
    looks,
    isLoggedIn,
}: {
    page: number;
    side: "left" | "right";
    looks: Look[];
    isLoggedIn: boolean;
}) {
    return (
        <div inert className="pointer-events-none relative h-full w-full overflow-hidden bg-background">
            <div
                className="absolute inset-y-0"
                style={{ width: "200%", left: side === "left" ? "0%" : "-100%" }}
            >
                <BookSpread page={page} looks={looks} isLoggedIn={isLoggedIn} staticMode />
            </div>
        </div>
    );
});

const FullBookLayer = memo(function FullBookLayer({
    page,
    looks,
    isLoggedIn,
}: {
    page: number;
    looks: Look[];
    isLoggedIn: boolean;
}) {
    return (
        <div inert className="pointer-events-none absolute inset-0 overflow-hidden bg-background">
            <BookSpread page={page} looks={looks} isLoggedIn={isLoggedIn} staticMode />
        </div>
    );
});

const FullSheetLayer = memo(function FullSheetLayer({
    page,
    looks,
    isLoggedIn,
}: {
    page: number;
    looks: Look[];
    isLoggedIn: boolean;
}) {
    return (
        <div inert className="pointer-events-none absolute inset-0 overflow-hidden bg-background">
            <Sheet page={page} looks={looks} isLoggedIn={isLoggedIn} staticMode />
        </div>
    );
});

type TurnViewProps = {
    turn: Turn;
    initialGrab: Point;
    width: number;
    height: number;
    looks: Look[];
    isLoggedIn: boolean;
};

// Zero-rerender 데스크톱 대각선 페이지 컬:
// 마운트 1회 이후 60/120fps 프레임마다 React 리렌더 없이 오직 DOM style만 직접 갱신
export const BookTurn = forwardRef<PageTurnHandle, TurnViewProps>(function BookTurn(
    { turn, initialGrab, width, height, looks, isLoggedIn },
    ref
) {
    const { from, to, dir, cornerY } = turn;
    const forward = dir === 1;
    const diag = Math.ceil(Math.hypot(width, height) * 2);

    const underShadowRef = useRef<HTMLDivElement>(null);
    const keepRef = useRef<HTMLDivElement>(null);
    const dropWrapRef = useRef<HTMLDivElement>(null);
    const foldedClipRef = useRef<HTMLDivElement>(null);
    const backTransformRef = useRef<HTMLDivElement>(null);
    const highlightRef = useRef<HTMLDivElement>(null);

    const applyGrab = useCallback(
        (grab: Point) => {
            const geom = computeCurlGeometry(grab, width, height, dir, true, cornerY);
            const shadowAlpha = Math.min(0.42, 0.14 + geom.curlDepth * 0.3);
            const sheenAlpha = Math.min(0.42, 0.12 + geom.curlDepth * 0.28);
            const shadowWidth = Math.round(32 + geom.curlDepth * 64);
            const curlHighlightWidth = Math.round(28 + geom.curlDepth * 52);

            if (underShadowRef.current) {
                const s = underShadowRef.current.style;
                s.left = `${geom.foldX.toFixed(2)}px`;
                s.top = `${geom.foldY.toFixed(2)}px`;
                s.width = `${shadowWidth}px`;
                s.transform = `translate3d(0, -50%, 0) rotate(${geom.foldAngleDeg.toFixed(3)}deg) translate3d(${-shadowWidth}px, 0, 0)`;
                s.background = `linear-gradient(to left, rgb(0 0 0 / ${shadowAlpha.toFixed(3)}), rgb(0 0 0 / ${(shadowAlpha * 0.35).toFixed(3)}) 45%, transparent)`;
            }

            if (keepRef.current) {
                keepRef.current.style.clipPath = geom.keepClip;
            }

            if (dropWrapRef.current) {
                dropWrapRef.current.style.filter = `drop-shadow(0 8px 22px rgba(0, 0, 0, ${(0.22 + geom.curlDepth * 0.25).toFixed(3)}))`;
            }

            if (foldedClipRef.current) {
                foldedClipRef.current.style.clipPath = geom.foldedClip;
            }

            if (backTransformRef.current) {
                backTransformRef.current.style.transform = geom.backTransform;
            }

            if (highlightRef.current) {
                const s = highlightRef.current.style;
                s.left = `${geom.foldX.toFixed(2)}px`;
                s.top = `${geom.foldY.toFixed(2)}px`;
                s.width = `${curlHighlightWidth}px`;
                s.transform = `translate3d(0, -50%, 0) rotate(${geom.foldAngleDeg.toFixed(3)}deg)`;
                s.background = `linear-gradient(to right, rgb(0 0 0 / ${(shadowAlpha * 0.65).toFixed(3)}) 0%, rgb(255 255 255 / ${sheenAlpha.toFixed(3)}) 22%, rgb(255 255 255 / ${(sheenAlpha * 0.25).toFixed(3)}) 55%, transparent 100%)`;
            }
        },
        [cornerY, dir, height, width]
    );

    useImperativeHandle(ref, () => ({ applyGrab }), [applyGrab]);

    useLayoutEffect(() => {
        applyGrab(initialGrab);
    }, [applyGrab, initialGrab]);

    return (
        <div
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 z-10 overflow-hidden bg-ink"
        >
            {/* 1. 정지 반대쪽 절반 */}
            <BookHalfLayer
                page={from}
                side={forward ? "left" : "right"}
                looks={looks}
                isLoggedIn={isLoggedIn}
                zIndex={1}
            />

            {/* 2. 바닥에 드러나는 다음 페이지 절반 */}
            <BookHalfLayer
                page={to}
                side={forward ? "right" : "left"}
                looks={looks}
                isLoggedIn={isLoggedIn}
                zIndex={2}
            />

            {/* 2-b. 아래 페이지 위 대각선 그림자 */}
            <div
                ref={underShadowRef}
                style={{
                    position: "absolute",
                    height: `${diag}px`,
                    transformOrigin: "0 50%",
                    pointerEvents: "none",
                    zIndex: 3,
                    willChange: "transform",
                }}
            />

            {/* 3. 아직 안 접힌 현재 페이지 절반 */}
            <div
                ref={keepRef}
                className="pointer-events-none absolute inset-0"
                style={{ zIndex: 4, willChange: "clip-path" }}
            >
                <FullBookLayer page={from} looks={looks} isLoggedIn={isLoggedIn} />
            </div>

            {/* 4. 접혀 넘어간 종이 뒷면 (완전 불투명 + 원통형 광택 + 대각선 입체 그림자) */}
            <div
                ref={dropWrapRef}
                className="pointer-events-none absolute inset-0"
                style={{ zIndex: 5 }}
            >
                <div
                    ref={foldedClipRef}
                    className="pointer-events-none absolute inset-0"
                    style={{ willChange: "clip-path" }}
                >
                    <div
                        ref={backTransformRef}
                        style={{
                            position: "absolute",
                            left: 0,
                            top: 0,
                            width: `${width / 2}px`,
                            height: `${height}px`,
                            transformOrigin: "0 0",
                            willChange: "transform",
                        }}
                    >
                        <BookBackPageContent
                            page={to}
                            side={forward ? "left" : "right"}
                            looks={looks}
                            isLoggedIn={isLoggedIn}
                        />
                    </div>

                    <div
                        ref={highlightRef}
                        style={{
                            position: "absolute",
                            height: `${diag}px`,
                            transformOrigin: "0 50%",
                            pointerEvents: "none",
                            willChange: "transform",
                        }}
                    />
                </div>
            </div>

            {/* 5. 중앙 책등 음영 */}
            <div
                aria-hidden="true"
                className="book-spine pointer-events-none absolute inset-y-0 left-1/2 w-20 -translate-x-1/2"
                style={{ zIndex: 6 }}
            />
        </div>
    );
});

// Zero-rerender 모바일 대각선 페이지 컬
export const SheetTurn = forwardRef<PageTurnHandle, TurnViewProps>(function SheetTurn(
    { turn, initialGrab, width, height, looks, isLoggedIn },
    ref
) {
    const { from, to, dir, cornerY } = turn;
    const forward = dir === 1;
    const diag = Math.ceil(Math.hypot(width, height) * 2);

    const topPage = forward ? from : to;
    const underPage = forward ? to : from;

    const underShadowRef = useRef<HTMLDivElement>(null);
    const keepRef = useRef<HTMLDivElement>(null);
    const dropWrapRef = useRef<HTMLDivElement>(null);
    const foldedClipRef = useRef<HTMLDivElement>(null);
    const backTransformRef = useRef<HTMLDivElement>(null);
    const highlightRef = useRef<HTMLDivElement>(null);

    const applyGrab = useCallback(
        (grab: Point) => {
            const geom = computeCurlGeometry(grab, width, height, 1, false, cornerY);
            const shadowAlpha = Math.min(0.44, 0.14 + geom.curlDepth * 0.3);
            const sheenAlpha = Math.min(0.45, 0.15 + geom.curlDepth * 0.3);
            const shadowWidth = Math.round(28 + geom.curlDepth * 56);
            const curlHighlightWidth = Math.round(34 + geom.curlDepth * 58);

            if (underShadowRef.current) {
                const s = underShadowRef.current.style;
                s.left = `${geom.foldX.toFixed(2)}px`;
                s.top = `${geom.foldY.toFixed(2)}px`;
                s.width = `${shadowWidth}px`;
                s.transform = `translate3d(0, -50%, 0) rotate(${geom.foldAngleDeg.toFixed(3)}deg) translate3d(${-shadowWidth}px, 0, 0)`;
                s.background = `linear-gradient(to left, rgb(0 0 0 / ${shadowAlpha.toFixed(3)}), rgb(0 0 0 / ${(shadowAlpha * 0.35).toFixed(3)}) 45%, transparent)`;
            }

            if (keepRef.current) {
                keepRef.current.style.clipPath = geom.keepClip;
            }

            if (dropWrapRef.current) {
                dropWrapRef.current.style.filter = `drop-shadow(0 8px 20px rgba(0, 0, 0, ${(0.22 + geom.curlDepth * 0.25).toFixed(3)}))`;
            }

            if (foldedClipRef.current) {
                foldedClipRef.current.style.clipPath = geom.foldedClip;
            }

            if (backTransformRef.current) {
                backTransformRef.current.style.transform = geom.backTransform;
            }

            if (highlightRef.current) {
                const s = highlightRef.current.style;
                s.left = `${geom.foldX.toFixed(2)}px`;
                s.top = `${geom.foldY.toFixed(2)}px`;
                s.width = `${curlHighlightWidth}px`;
                s.transform = `translate3d(0, -50%, 0) rotate(${geom.foldAngleDeg.toFixed(3)}deg)`;
                s.background = `linear-gradient(to right, rgb(0 0 0 / ${(shadowAlpha * 0.55).toFixed(3)}) 0%, rgb(255 255 255 / ${sheenAlpha.toFixed(3)}) 26%, rgb(235 235 235 / 0.25) 65%, rgb(0 0 0 / 0.08) 100%)`;
            }
        },
        [cornerY, height, width]
    );

    useImperativeHandle(ref, () => ({ applyGrab }), [applyGrab]);

    useLayoutEffect(() => {
        applyGrab(initialGrab);
    }, [applyGrab, initialGrab]);

    return (
        <div
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 z-10 overflow-hidden bg-ink"
        >
            <div className="absolute inset-0" style={{ zIndex: 1 }}>
                <FullSheetLayer page={underPage} looks={looks} isLoggedIn={isLoggedIn} />
            </div>

            <div
                ref={underShadowRef}
                style={{
                    position: "absolute",
                    height: `${diag}px`,
                    transformOrigin: "0 50%",
                    pointerEvents: "none",
                    zIndex: 2,
                    willChange: "transform",
                }}
            />

            <div
                ref={keepRef}
                className="pointer-events-none absolute inset-0"
                style={{ zIndex: 3, willChange: "clip-path" }}
            >
                <FullSheetLayer page={topPage} looks={looks} isLoggedIn={isLoggedIn} />
            </div>

            <div
                ref={dropWrapRef}
                className="pointer-events-none absolute inset-0"
                style={{ zIndex: 4 }}
            >
                <div
                    ref={foldedClipRef}
                    className="pointer-events-none absolute inset-0"
                    style={{ background: "var(--surface)", willChange: "clip-path" }}
                >
                    <div
                        ref={backTransformRef}
                        style={{
                            position: "absolute",
                            left: 0,
                            top: 0,
                            width: `${width}px`,
                            height: `${height}px`,
                            transformOrigin: "0 0",
                            opacity: 0.14,
                            willChange: "transform",
                        }}
                    >
                        <FullSheetLayer page={topPage} looks={looks} isLoggedIn={isLoggedIn} />
                    </div>

                    <div
                        ref={highlightRef}
                        style={{
                            position: "absolute",
                            height: `${diag}px`,
                            transformOrigin: "0 50%",
                            pointerEvents: "none",
                            willChange: "transform",
                        }}
                    />
                </div>
            </div>
        </div>
    );
});
