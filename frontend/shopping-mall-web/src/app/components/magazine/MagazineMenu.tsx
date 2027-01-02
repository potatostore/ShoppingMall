'use client';

import { useCallback, useState } from "react";
import MenuOverlay from "../MenuOverlay";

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
    const close = useCallback(() => setOpen(false), []);

    return (
        <div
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
                onClick={() => setOpen(true)}
                aria-haspopup="dialog"
                aria-expanded={open}
                aria-label="메뉴 열기"
                className="relative flex h-12 w-12 cursor-pointer items-center justify-center"
            >
                <span className="absolute left-3 top-[20px] h-px w-6 bg-current" />
                <span className="absolute left-3 top-[27px] h-px w-6 bg-current" />
            </button>

            {open && (
                <MenuOverlay
                    isLoggedIn={isLoggedIn}
                    onClose={close}
                    onJumpCover={onJumpCover}
                    onJumpIndex={onJumpIndex}
                />
            )}
        </div>
    );
}
