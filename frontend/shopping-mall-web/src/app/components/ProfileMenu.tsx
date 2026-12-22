'use client';

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { CLIENT_API_URL, authFetch } from "@/lib/api";

const logoutApiUrl = `${CLIENT_API_URL}/users/logout`;

export default function ProfileMenu() {
    const router = useRouter();
    const [open, setOpen] = useState(false);
    const [loggingOut, setLoggingOut] = useState(false);
    const menuRef = useRef<HTMLDivElement>(null);

    useEffect(() => {
        if (!open) return;

        const handleClickOutside = (e: MouseEvent) => {
            if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
                setOpen(false);
            }
        };
        const handleKeyDown = (e: KeyboardEvent) => {
            if (e.key === "Escape") setOpen(false);
        };

        document.addEventListener("mousedown", handleClickOutside);
        document.addEventListener("keydown", handleKeyDown);
        return () => {
            document.removeEventListener("mousedown", handleClickOutside);
            document.removeEventListener("keydown", handleKeyDown);
        };
    }, [open]);

    const handleLogout = async () => {
        setLoggingOut(true);
        try {
            await authFetch(logoutApiUrl, { method: "DELETE" });
        } catch {
            // 통신 실패해도 로그인 페이지로 이동
        } finally {
            setOpen(false);
            setLoggingOut(false);
            router.push("/login");
            router.refresh();
        }
    };

    return (
        <div ref={menuRef} className="relative">
            <button
                type="button"
                onClick={() => setOpen((prev) => !prev)}
                aria-expanded={open}
                aria-label="내 계정 메뉴"
                className="inline-flex h-11 cursor-pointer items-center border border-line-strong bg-background px-3 text-xs font-medium text-ink transition-colors hover:bg-ink hover:text-on-ink"
            >
                내 정보
            </button>

            {open && (
                <div className="absolute right-0 top-11 z-40 w-40 border border-line-strong bg-background py-1 text-sm text-ink">
                    <Link
                        href="/profile"
                        onClick={() => setOpen(false)}
                        className="block px-4 py-2 transition-colors hover:bg-surface"
                    >
                        내 정보
                    </Link>
                    <Link
                        href="/orders"
                        onClick={() => setOpen(false)}
                        className="block px-4 py-2 transition-colors hover:bg-surface"
                    >
                        주문 내역
                    </Link>
                    <Link
                        href="/likes"
                        onClick={() => setOpen(false)}
                        className="block px-4 py-2 transition-colors hover:bg-surface"
                    >
                        찜한 상품
                    </Link>
                    <div className="my-1 border-t border-line" />
                    <button
                        type="button"
                        onClick={handleLogout}
                        disabled={loggingOut}
                        className="block w-full cursor-pointer px-4 py-2 text-left text-ink-secondary transition-colors hover:bg-surface hover:text-ink disabled:opacity-45"
                    >
                        {loggingOut ? "로그아웃 중..." : "로그아웃"}
                    </button>
                </div>
            )}
        </div>
    );
}
