import Link from "next/link";
import type { ReactNode } from "react";

type ActionLinkProps = {
    href: string;
    variant?: "primary" | "secondary";
    children: ReactNode;
    className?: string;
};

// 직각 행동 링크 (규칙집 8장 Button): 주요 = 높이 56px 검정 바탕, 보조 = 높이 44px 1px 진한 테두리
const VARIANT: Record<NonNullable<ActionLinkProps["variant"]>, string> = {
    primary: "h-14 bg-ink px-8 text-base text-on-ink hover:bg-ink/85",
    secondary: "h-11 border border-line-strong bg-background px-5 text-sm text-ink hover:bg-surface",
};

export default function ActionLink({ href, variant = "primary", children, className = "" }: ActionLinkProps) {
    return (
        <Link
            href={href}
            className={`inline-flex items-center justify-center font-medium transition-colors ${VARIANT[variant]} ${className}`}
        >
            {children}
        </Link>
    );
}
