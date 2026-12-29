'use client';

import Link from "next/link";
import { useEffect, useRef, useState } from "react";

export default function MagazineMenu({
    pageLabel,
    dark = false,
    isLoggedIn,
    showIndexButton,
    onJumpIndex,
    onJumpCover,
}: {
    pageLabel: string | null;
    dark?: boolean;
    isLoggedIn: boolean;
    showIndexButton: boolean;
    onJumpIndex: () => void;
    onJumpCover: () => void;
}) {
    const [open, setOpen] = useState(false);
    const rootRef = useRef<HTMLDivElement>(null);

    useEffect(() => {
        if (!open) return;

        const handlePointerDown = (e: PointerEvent) => {
            if (!rootRef.current?.contains(e.target as Node)) setOpen(false);
        };
        const handleKeyDown = (e: KeyboardEvent) => {
            if (e.key === "Escape") setOpen(false);
        };

        window.addEventListener("pointerdown", handlePointerDown);
        window.addEventListener("keydown", handleKeyDown);
        return () => {
            window.removeEventListener("pointerdown", handlePointerDown);
            window.removeEventListener("keydown", handleKeyDown);
        };
    }, [open]);

    const links = [
        { href: "/products", label: "전체 상품" },
        { href: "/cart", label: "장바구니" },
        ...(isLoggedIn ? [{ href: "/likes", label: "찜한 상품" }, { href: "/orders", label: "주문 내역" }] : []),
        { href: "/support", label: "고객센터" },
        isLoggedIn ? { href: "/profile", label: "내 정보" } : { href: "/login", label: "로그인" },
    ];

    return (
        <div
            ref={rootRef}
            className={`absolute right-2 top-[6px] z-30 flex items-center gap-2.5 ${
                dark ? "text-on-ink" : "text-ink"
            }`}
        >
            {pageLabel && (
                <span
                    aria-hidden="true"
                    className={`pt-0.5 text-[13px] leading-[18px] tabular-nums ${
                        dark ? "text-on-ink" : "text-ink-secondary"
                    }`}
                >
                    {pageLabel}
                </span>
            )}
            {showIndexButton && (
                <button
                    type="button"
                    onClick={onJumpIndex}
                    className="inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-2 text-[13px] font-medium underline-offset-4 hover:underline"
                >
                    목차
                </button>
            )}

            <button
                type="button"
                onClick={() => setOpen((prev) => !prev)}
                aria-expanded={open}
                aria-controls="magazine-menu"
                aria-label={open ? "메뉴 닫기" : "메뉴 열기"}
                className="relative flex h-12 w-12 cursor-pointer items-center justify-center"
            >
                <span
                    className={`absolute left-3 h-px w-6 bg-current transition-transform duration-200 ${
                        open ? "top-[23px] rotate-45" : "top-[20px]"
                    }`}
                />
                <span
                    className={`absolute left-3 h-px w-6 bg-current transition-transform duration-200 ${
                        open ? "top-[23px] -rotate-45" : "top-[27px]"
                    }`}
                />
            </button>

            {open && (
                <nav
                    id="magazine-menu"
                    className="absolute right-3 top-13 z-30 min-w-44 border border-line-strong bg-background py-1 text-sm text-ink"
                >
                    <button
                        type="button"
                        onClick={() => {
                            setOpen(false);
                            onJumpCover();
                        }}
                        className="block w-full cursor-pointer px-4 py-2.5 text-left text-ink-secondary hover:bg-surface hover:text-ink"
                    >
                        표지
                    </button>
                    <button
                        type="button"
                        onClick={() => {
                            setOpen(false);
                            onJumpIndex();
                        }}
                        className="block w-full cursor-pointer px-4 py-2.5 text-left text-ink-secondary hover:bg-surface hover:text-ink"
                    >
                        목차
                    </button>
                    <div className="my-1 border-t border-line" />
                    {links.map((link) => (
                        <Link
                            key={link.href}
                            href={link.href}
                            onClick={() => setOpen(false)}
                            className="block px-4 py-2.5 font-medium transition-colors hover:bg-surface"
                        >
                            {link.label}
                        </Link>
                    ))}
                </nav>
            )}
        </div>
    );
}
