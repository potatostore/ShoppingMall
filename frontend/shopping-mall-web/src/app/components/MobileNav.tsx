'use client';

import Link from "next/link";
import { useEffect, useRef, useState } from "react";

export default function MobileNav({ isLoggedIn }: { isLoggedIn: boolean }) {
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
        { href: "/", label: "매거진" },
        { href: "/products", label: "전체 상품" },
        { href: "/cart", label: "장바구니" },
        ...(isLoggedIn ? [{ href: "/likes", label: "찜한 상품" }, { href: "/orders", label: "주문 내역" }] : []),
        { href: "/support", label: "고객센터" },
        isLoggedIn ? { href: "/profile", label: "내 정보" } : { href: "/login", label: "로그인" },
    ];

    return (
        <div ref={rootRef} className="relative sm:hidden">
            <button
                type="button"
                onClick={() => setOpen((prev) => !prev)}
                aria-expanded={open}
                aria-label={open ? "메뉴 닫기" : "메뉴 열기"}
                className="relative flex h-11 w-11 cursor-pointer items-center justify-center border border-line bg-background"
            >
                <span className={`absolute left-2 right-2 top-1/2 h-px bg-ink transition-transform duration-200 ${open ? "rotate-45" : "-translate-y-[3px]"}`} />
                <span className={`absolute left-2 right-2 top-1/2 h-px bg-ink transition-transform duration-200 ${open ? "-rotate-45" : "translate-y-[3px]"}`} />
            </button>

            {open && (
                <nav className="absolute right-0 top-12 z-40 w-44 border border-line-strong bg-background py-1 text-sm text-ink">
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
