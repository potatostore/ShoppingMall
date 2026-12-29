'use client';

type QuantityStepperProps = {
    value: number;
    min?: number;
    max?: number;
    onChange: (next: number) => void;
    className?: string;
};

export default function QuantityStepper({
    value,
    min = 1,
    max,
    onChange,
    className = "",
}: QuantityStepperProps) {
    const clamp = (n: number) => {
        if (Number.isNaN(n) || n < min) return min;
        if (max !== undefined && n > max) return max;
        return n;
    };

    return (
        <div className={`inline-flex items-center ${className}`}>
            <button
                type="button"
                onClick={() => onChange(clamp(value - 1))}
                disabled={value <= min}
                aria-label="수량 줄이기"
                className="flex h-11 w-11 cursor-pointer items-center justify-center text-lg text-ink transition-opacity hover:opacity-70 disabled:cursor-not-allowed disabled:text-ink-muted/40"
            >
                −
            </button>
            <input
                type="number"
                min={min}
                max={max}
                value={value}
                onChange={(e) => onChange(clamp(Number(e.target.value)))}
                aria-label="수량"
                className="h-11 w-8 bg-transparent text-center text-base tabular-nums text-ink focus-visible:outline-2 focus-visible:outline-ink [appearance:textfield] [&::-webkit-inner-spin-button]:appearance-none [&::-webkit-outer-spin-button]:appearance-none"
            />
            <button
                type="button"
                onClick={() => onChange(clamp(value + 1))}
                disabled={max !== undefined && value >= max}
                aria-label="수량 늘리기"
                className="flex h-11 w-11 cursor-pointer items-center justify-center text-lg text-ink transition-opacity hover:opacity-70 disabled:cursor-not-allowed disabled:text-ink-muted/40"
            >
                +
            </button>
        </div>
    );
}
