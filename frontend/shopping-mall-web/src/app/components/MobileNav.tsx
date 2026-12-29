'use client';

import { useCallback, useState } from "react";
import MenuOverlay from "./MenuOverlay";

// 모든 부수 화면 우상단의 `=` 메뉴 버튼 (규칙집 6장 7번). 누르면 화면 전체를 덮는 메뉴가 열린다
export default function MobileNav({ isLoggedIn, light = false }: { isLoggedIn: boolean; light?: boolean }) {
    const [open, setOpen] = useState(false);
    const close = useCallback(() => setOpen(false), []);

    return (
        <div className={`relative ${light ? "text-on-ink" : "text-ink"}`}>
            <button
                type="button"
                onClick={() => setOpen(true)}
                aria-haspopup="dialog"
                aria-expanded={open}
                aria-label="메뉴 열기"
                className="relative flex h-12 w-12 cursor-pointer items-center justify-center"
            >
                <span className="absolute left-3 top-[20px] h-px w-6 bg-current" />
                <span className="absolute left-3 top-[27px] h-px w-6 bg-current" />
            </button>

            {open && <MenuOverlay isLoggedIn={isLoggedIn} onClose={close} />}
        </div>
    );
}
