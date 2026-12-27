import type { InputHTMLAttributes } from "react";

type FormFieldProps = InputHTMLAttributes<HTMLInputElement> & {
    id: string;
    label: string;
    hint?: string;
    error?: string;
};

export default function FormField({ id, label, hint, error, className = "", ...inputProps }: FormFieldProps) {
    return (
        <div className="flex flex-col gap-1.5">
            <label htmlFor={id} className="text-xs font-medium tracking-tight text-ink">
                {label}
            </label>
            {/* 모바일 16px(자동 확대 방지), 포커스는 2px 표시 (규칙집 3장 8번, 7장 2번) */}
            <input
                id={id}
                aria-describedby={error ? `${id}-error` : hint ? `${id}-hint` : undefined}
                aria-invalid={error ? true : undefined}
                className={`h-11 border ${error ? "border-danger" : "border-line"} bg-background px-3.5 text-base text-ink transition-colors placeholder:text-ink-muted read-only:bg-surface focus:border-line-strong focus:outline-2 focus:outline-offset-[-1px] focus:outline-ink sm:text-sm ${className}`}
                {...inputProps}
            />
            {error ? (
                <p id={`${id}-error`} className="text-xs text-danger">
                    {error}
                </p>
            ) : (
                hint && (
                    <p id={`${id}-hint`} className="text-xs text-ink-muted">
                        {hint}
                    </p>
                )
            )}
        </div>
    );
}
