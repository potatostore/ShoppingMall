import type { ReactNode } from "react";

type PageShellProps = {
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
    eyebrow,
    title,
    description,
    actions,
    size = "lg",
    children,
}: PageShellProps) {
    return (
        <main className={`mx-auto w-full ${WIDTH[size]} px-5 py-10 sm:px-8 sm:py-14`}>
            <header className="mb-8 flex flex-wrap items-end justify-between gap-4 border-b border-line-strong pb-5">
                <div>
                    {eyebrow && (
                        <p className="text-xs text-ink-muted">
                            {eyebrow}
                        </p>
                    )}
                    <h1 className="mt-1 text-2xl font-semibold tracking-tight text-ink sm:text-[28px]">
                        {title}
                    </h1>
                    {description && (
                        <p className="mt-1.5 text-sm text-ink-secondary">{description}</p>
                    )}
                </div>
                {actions && <div className="flex items-center gap-3">{actions}</div>}
            </header>
            {children}
        </main>
    );
}
