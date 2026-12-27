'use client';

import Link from "next/link";
import { useEffect, useRef, useState } from "react";

export default function MagazineMenu({
    pageLabel,
    isLoggedIn,
    showIndexButton,
    onJumpIndex,
    onJumpCover,
}: {
    pageLabel: string | null;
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
        <div ref={rootRef} className="absolute right-2 top-2 z-30 flex items-center gap-1.5 book:right-4 book:top-2">
            {pageLabel && (
                <span
                    aria-hidden="true"
                    className="flex h-11 items-center border border-ink/20 bg-background/90 px-2.5 text-xs tabular-nums text-ink-secondary"
                >
                    {pageLabel}
                </span>
            )}
            {showIndexButton && (
                <button
                    type="button"
                    onClick={onJumpIndex}
                    className="h-11 cursor-pointer border border-ink/20 bg-background/90 px-3 text-xs font-medium text-ink transition-colors hover:border-ink hover:bg-ink hover:text-on-ink"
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
                className="relative flex h-11 w-11 cursor-pointer items-center justify-center border border-ink/20 bg-background/90 transition-colors hover:border-ink"
            >
                <span
                    className={`absolute left-3 right-3 top-1/2 h-px bg-ink transition-transform duration-200 ${
                        open ? "rotate-45" : "-translate-y-[3px]"
                    }`}
                />
                <span
                    className={`absolute left-3 right-3 top-1/2 h-px bg-ink transition-transform duration-200 ${
                        open ? "-rotate-45" : "translate-y-[3px]"
                    }`}
                />
            </button>

            {open && (
                <nav
                    id="magazine-menu"
                    className="absolute right-0 top-12 z-30 min-w-44 border border-line-strong bg-background py-1 text-sm text-ink"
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
