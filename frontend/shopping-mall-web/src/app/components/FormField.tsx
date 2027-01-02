import type { InputHTMLAttributes } from "react";

type FormFieldProps = InputHTMLAttributes<HTMLInputElement> & {
    id: string;
    label: string;
    hint?: string;
    error?: string;
};

export default function FormField({ id, label, hint, error, className = "", ...inputProps }: FormFieldProps) {
    return (
        <div className="flex flex-col">
            <label htmlFor={id} className="text-xs leading-[18px] text-ink-secondary">
                {label}
            </label>
            {/* 모바일·데스크톱 공통 16px, 아래 밑줄 직각형, 포커스 2px 표시 (규칙집 3장 8번, 7장 2번, 8장) */}
            <input
                id={id}
                aria-describedby={error ? `${id}-error` : hint ? `${id}-hint` : undefined}
                aria-invalid={error ? true : undefined}
                className={`h-11 rounded-none border-0 ${
                    error ? "border-b-2 border-danger" : "border-b border-ink"
                } bg-transparent px-0 text-base text-ink transition-colors placeholder:text-ink-muted read-only:cursor-default focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ink ${className}`}
                {...inputProps}
            />
            {error ? (
                <p id={`${id}-error`} role="alert" className="mt-1 text-[13px] leading-5 text-danger">
                    {error}
                </p>
            ) : (
                hint && (
                    <p id={`${id}-hint`} className="mt-1 text-xs leading-[18px] text-ink-muted">
                        {hint}
                    </p>
                )
            )}
        </div>
    );
}
