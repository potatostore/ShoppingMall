import Link from "next/link";
import type { ReactNode } from "react";

type EmptyStateProps = {
    title: string;
    description?: string;
    actionHref?: string;
    actionLabel?: string;
    extra?: ReactNode;
};

export default function EmptyState({
    title,
    description,
    actionHref,
    actionLabel,
    extra,
}: EmptyStateProps) {
    return (
        <div className="border border-line bg-surface px-6 py-14 text-center">
            <p className="text-base font-medium text-ink">{title}</p>
            {description && <p className="mt-2 text-sm text-ink-secondary">{description}</p>}
            {actionHref && actionLabel && (
                <Link
                    href={actionHref}
                    className="mt-6 inline-flex h-10 items-center justify-center border border-ink bg-ink px-5 text-xs font-medium text-on-ink transition-colors hover:bg-ink/85"
                >
                    {actionLabel}
                </Link>
            )}
            {extra}
        </div>
    );
}
