'use client';

import Link from "next/link";
import { MESSAGES } from "@/lib/messages";
import React, { useState } from "react";
import { CLIENT_API_URL } from "@/lib/api";
import FormField from "../components/FormField";
import Button from "../components/ui/Button";
import PageShell from "../components/ui/PageShell";
import StatusBanner from "../components/ui/StatusBanner";

const findIdApiUrl = `${CLIENT_API_URL}/users/find-id`;

export default function FindIdPage() {
    const [name, setName] = useState<string>("");
    const [phoneNumber, setPhoneNumber] = useState<string>("");
    const [submitting, setSubmitting] = useState<boolean>(false);
    const [result, setResult] = useState<string | null>(null);
    const [error, setError] = useState<string | null>(null);

    const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
        e.preventDefault();
        setSubmitting(true);
        setResult(null);
        setError(null);

        try {
            const params = new URLSearchParams({ name, phoneNumber });
            const response = await fetch(`${findIdApiUrl}?${params.toString()}`);

            if (!response.ok) {
                setError("일치하는 회원 정보가 없습니다. 이름과 휴대폰 번호를 다시 확인해 주세요.");
                return;
            }

            const { data } = await response.json();
            setResult(data);
        } catch {
            setError(MESSAGES.network);
        } finally {
            setSubmitting(false);
        }
    };

    return (
        <PageShell eyebrow="계정" title="아이디 찾기" description="가입할 때 입력한 이름과 휴대폰 번호로 이메일을 찾습니다." size="sm">
            <form onSubmit={handleSubmit} className="flex flex-col gap-5">
                <FormField
                    id="find-id-name"
                    label="이름"
                    type="text"
                    placeholder="홍길동"
                    required
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                />
                <FormField
                    id="find-id-phone"
                    label="휴대폰 번호"
                    type="tel"
                    placeholder="01012345678"
                    required
                    value={phoneNumber}
                    onChange={(e) => setPhoneNumber(e.target.value)}
                />

                <Button type="submit" variant="primary" size="lg" fullWidth disabled={submitting}>
                    {submitting ? "조회 중..." : "아이디 찾기"}
                </Button>
            </form>

            {result && (
                <div className="mt-6">
                    <StatusBanner tone="success">
                        가입하신 이메일: <span className="font-semibold">{result}</span>
                    </StatusBanner>
                </div>
            )}
            {error && (
                <div className="mt-6">
                    <StatusBanner tone="error">{error}</StatusBanner>
                </div>
            )}

            <div className="mt-8 text-center">
                <Link href="/login" className="inline-flex min-h-11 items-center px-1 text-sm text-ink-secondary underline underline-offset-4 hover:text-ink">
                    로그인으로 돌아가기
                </Link>
            </div>
        </PageShell>
    );
}
