'use client';

import { useState } from "react";
import { SOCIAL_PROVIDERS, SocialLoginError, startSocialLogin, type SocialProvider } from "@/lib/socialLogin";
import StatusBanner from "./ui/StatusBanner";

export default function SocialLoginButtons({
    providers = SOCIAL_PROVIDERS.map((provider) => provider.id),
    action = "로그인",
}: {
    providers?: SocialProvider[];
    action?: string;
}) {
    const [pending, setPending] = useState<SocialProvider | null>(null);
    const [error, setError] = useState<string | null>(null);

    const handleClick = async (provider: SocialProvider) => {
        setPending(provider);
        setError(null);
        try {
            await startSocialLogin(provider);
        } catch (e) {
            setError(
                e instanceof SocialLoginError
                    ? e.message
                    : "로그인을 시작하지 못했습니다. 잠시 후 다시 시도해 주세요."
            );
        } finally {
            setPending(null);
        }
    };

    return (
        <div className="flex flex-col gap-2.5">
            {SOCIAL_PROVIDERS.filter((provider) => providers.includes(provider.id)).map((provider) => (
                <button
                    key={provider.id}
                    type="button"
                    onClick={() => handleClick(provider.id)}
                    disabled={pending !== null}
                    className="h-11 cursor-pointer border border-line bg-background text-sm font-medium text-ink transition-colors hover:border-line-strong hover:bg-surface disabled:cursor-not-allowed disabled:opacity-45"
                >
                    {pending === provider.id
                        ? `${provider.label} 로그인 화면으로 이동 중...`
                        : `${provider.label}로 ${action}`}
                </button>
            ))}
            {error && <StatusBanner tone="error">{error}</StatusBanner>}
        </div>
    );
}
