'use client';

import Image from "next/image";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { CLIENT_API_URL, authFetch } from "@/lib/api";
import { SITE } from "@/lib/site";

const logoutApiUrl = `${CLIENT_API_URL}/users/logout`;

type MenuItem = { label: string; href?: string; onSelect?: () => void };

// 화면 전체를 덮는 어두운 메뉴 (규칙집 6장 7번). 매거진 메뉴와 부수 화면 메뉴가 함께 쓴다
export default function MenuOverlay({
    isLoggedIn,
    onClose,
    onJumpCover,
    onJumpIndex,
}: {
    isLoggedIn: boolean;
    onClose: () => void;
    onJumpCover?: () => void;
    onJumpIndex?: () => void;
}) {
    const router = useRouter();
    const [loggingOut, setLoggingOut] = useState(false);
    const closeButtonRef = useRef<HTMLButtonElement>(null);
    const onCloseRef = useRef(onClose);

    useEffect(() => {
        onCloseRef.current = onClose;
    }, [onClose]);

    // 열려 있는 동안 배경 스크롤을 잠그고, Escape 로 닫고, 닫기 버튼에 포커스를 둔다
    useEffect(() => {
        const previousOverflow = document.body.style.overflow;
        document.body.style.overflow = "hidden";
        closeButtonRef.current?.focus();

        const handleKeyDown = (e: KeyboardEvent) => {
            if (e.key === "Escape") onCloseRef.current();
        };
        window.addEventListener("keydown", handleKeyDown);
        return () => {
            window.removeEventListener("keydown", handleKeyDown);
            document.body.style.overflow = previousOverflow;
        };
    }, []);

    const handleLogout = async () => {
        setLoggingOut(true);
        try {
            await authFetch(logoutApiUrl, { method: "DELETE" });
        } catch {
            // 통신에 실패해도 로그인 화면으로 이동한다
        } finally {
            onClose();
            setLoggingOut(false);
            router.push("/login");
            router.refresh();
        }
    };

    const items: MenuItem[] = [
        onJumpCover ? { label: "표지", onSelect: onJumpCover } : { label: "표지", href: "/" },
        onJumpIndex ? { label: "목차", onSelect: onJumpIndex } : { label: "목차", href: "/?page=2" },
        { label: "전체 상품", href: "/products" },
        { label: "장바구니", href: "/cart" },
        ...(isLoggedIn
            ? [
                  { label: "찜한 상품", href: "/likes" },
                  { label: "주문 내역", href: "/orders" },
              ]
            : []),
        { label: "고객센터", href: "/support" },
        isLoggedIn ? { label: "내 정보", href: "/profile" } : { label: "로그인", href: "/login" },
    ];

    const itemClass =
        "flex h-[68px] w-full cursor-pointer items-center text-left font-display text-4xl font-normal leading-none text-on-ink underline-offset-8 hover:underline focus-visible:underline";

    return createPortal(
        <div
            role="dialog"
            aria-modal="true"
            aria-label="메뉴"
            className="fixed inset-0 z-50 flex flex-col bg-ink text-on-ink"
        >
            <Image
                src="/magazine/look-3.jpg"
                alt=""
                fill
                sizes="100vw"
                className="object-cover object-[50%_30%]"
            />
            <div aria-hidden="true" className="absolute inset-0 bg-ink/[0.82]" />

            <div className="relative flex h-16 shrink-0 items-center justify-between pl-5 pr-2 sm:pl-8 sm:pr-5">
                <p className="font-display text-[22px] font-normal leading-[1.15]">{SITE.name}</p>
                <button
                    ref={closeButtonRef}
                    type="button"
                    onClick={onClose}
                    aria-label="메뉴 닫기"
                    className="relative flex h-12 w-12 cursor-pointer items-center justify-center"
                >
                    <span className="absolute left-3 top-[23px] h-px w-6 rotate-45 bg-current" />
                    <span className="absolute left-3 top-[23px] h-px w-6 -rotate-45 bg-current" />
                </button>
            </div>

            <nav
                aria-label="전체 메뉴"
                className="relative mx-auto min-h-0 w-full max-w-6xl flex-1 overflow-y-auto px-5 sm:px-8"
            >
                {items.map((item) =>
                    item.href ? (
                        <Link key={item.label} href={item.href} onClick={onClose} className={itemClass}>
                            {item.label}
                        </Link>
                    ) : (
                        <button
                            key={item.label}
                            type="button"
                            onClick={() => {
                                onClose();
                                item.onSelect?.();
                            }}
                            className={itemClass}
                        >
                            {item.label}
                        </button>
                    )
                )}
            </nav>

            {isLoggedIn && (
                <div className="relative mx-auto w-full max-w-6xl shrink-0 px-5 pb-6 pt-2 sm:px-8">
                    <button
                        type="button"
                        onClick={handleLogout}
                        disabled={loggingOut}
                        className="-ml-2.5 inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-2.5 text-sm text-on-ink underline underline-offset-4 transition-opacity hover:opacity-70 disabled:opacity-45"
                    >
                        {loggingOut ? "로그아웃 중..." : "로그아웃"}
                    </button>
                </div>
            )}
        </div>,
        document.body
    );
}
