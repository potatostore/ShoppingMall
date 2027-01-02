import type { ReactNode } from "react";

type PageShellProps = {
    /** 더 이상 화면에 표시하지 않는다 (방향 A: 작은 머리말 폐지, 규칙집 8장 PageShell). 기존 호출부 호환용 */
    eyebrow?: string;
    title: string;
    description?: string;
    actions?: ReactNode;
    size?: "sm" | "md" | "lg";
    children: ReactNode;
};

const WIDTH: Record<NonNullable<PageShellProps["size"]>, string> = {
    sm: "max-w-md",
    md: "max-w-3xl",
    lg: "max-w-6xl",
};

export default function PageShell({
    title,
    description,
    actions,
    size = "lg",
    children,
}: PageShellProps) {
    return (
        <main className={`mx-auto w-full ${WIDTH[size]} px-5 pb-16 pt-4 sm:px-8 sm:pt-10`}>
            <header className="mb-8 flex flex-wrap items-end justify-between gap-4">
                <div>
                    <h1 className="font-display text-[40px] font-normal leading-[1.15] text-ink">{title}</h1>
                    {description && <p className="mt-2 text-sm text-ink-secondary">{description}</p>}
                </div>
                {actions && <div className="flex items-center gap-3">{actions}</div>}
            </header>
            {children}
        </main>
    );
}
