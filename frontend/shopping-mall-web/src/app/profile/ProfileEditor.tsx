'use client';

import React, { useState } from "react";
import { MESSAGES, logServerMessage } from "@/lib/messages";
import { CLIENT_API_URL, authFetch } from "@/lib/api";
import Button from "../components/ui/Button";
import StatusBanner from "../components/ui/StatusBanner";

const userApiUrl = `${CLIENT_API_URL}/users`;

type UserProfile = {
    userId: number;
    name: string;
    email: string;
    role: string;
    phoneNumber: string;
    birthday: string;
};

type EditableField = "name" | "email" | "phoneNumber" | "birthday";

export default function ProfileEditor({ profile }: { profile: UserProfile }) {
    const [editing, setEditing] = useState(false);
    const [saving, setSaving] = useState(false);
    const [current, setCurrent] = useState(profile);
    const [form, setForm] = useState(profile);
    const [feedback, setFeedback] = useState<{ tone: "success" | "error"; text: string } | null>(null);

    const handleFieldChange = (field: EditableField, value: string) => {
        setForm((prev) => ({ ...prev, [field]: value }));
    };

    const handleStartEdit = () => {
        setForm(current);
        setFeedback(null);
        setEditing(true);
    };

    const handleCancelEdit = () => {
        setForm(current);
        setFeedback(null);
        setEditing(false);
    };

    const handleSave = async (e: React.FormEvent<HTMLFormElement>) => {
        e.preventDefault();
        setSaving(true);
        setFeedback(null);
        try {
            const response = await authFetch(`${userApiUrl}/me`, {
                method: "PATCH",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({
                    name: form.name,
                    email: form.email,
                    phoneNumber: form.phoneNumber,
                    birthday: form.birthday,
                }),
            });

            if (!response.ok) {
                const body = await response.json().catch(() => null);
                logServerMessage("profile", body);
                setFeedback({ tone: "error", text: "내 정보를 저장하지 못했습니다. 입력한 내용을 확인한 뒤 다시 시도해 주세요." });
                return;
            }

            const { data } = await response.json();
            setCurrent(data);
            setEditing(false);
            setFeedback({ tone: "success", text: "내 정보가 저장되었습니다." });
        } catch {
            setFeedback({ tone: "error", text: MESSAGES.network });
        } finally {
            setSaving(false);
        }
    };

    const editableRows: { field: EditableField; label: string; type: string }[] = [
        { field: "name", label: "이름", type: "text" },
        { field: "email", label: "이메일", type: "email" },
        { field: "phoneNumber", label: "휴대폰 번호", type: "tel" },
        { field: "birthday", label: "생년월일", type: "date" },
    ];

    return (
        <form onSubmit={handleSave} className="border border-line-strong bg-background p-6 sm:p-8">
            <div className="mb-6 flex items-center justify-between border-b border-line pb-5">
                <div className="flex items-center gap-4">
                    <div className="flex h-12 w-12 items-center justify-center border border-ink bg-ink text-base font-medium text-on-ink">
                        {current.name.slice(0, 1)}
                    </div>
                    <div>
                        <p className="text-base font-semibold text-ink">{current.name}</p>
                        <p className="text-xs text-ink-secondary">{current.email}</p>
                    </div>
                </div>
                {current.role === "ADMIN" && (
                    <span className="border border-ink px-2 py-0.5 text-xs text-ink">
                        관리자
                    </span>
                )}
            </div>

            <dl className="divide-y divide-line text-sm">
                {editableRows.map(({ field, label, type }) => (
                    <div key={field} className="flex flex-col gap-2 py-3.5 sm:flex-row sm:items-center sm:justify-between">
                        <dt className="text-xs font-medium text-ink-secondary">{label}</dt>
                        {editing ? (
                            <input
                                type={type}
                                value={form[field]}
                                onChange={(e) => handleFieldChange(field, e.target.value)}
                                className="h-11 border border-line bg-background px-3 text-base sm:text-sm text-ink focus:border-line-strong focus:outline-2 focus:outline-offset-[-1px] focus:outline-ink sm:w-64 sm:text-right"
                            />
                        ) : (
                            <dd className="font-medium text-ink">{current[field]}</dd>
                        )}
                    </div>
                ))}
            </dl>

            {feedback && (
                <div className="mt-5">
                    <StatusBanner tone={feedback.tone}>{feedback.text}</StatusBanner>
                </div>
            )}

            <div className="mt-6 flex gap-3">
                {editing ? (
                    <>
                        <Button type="submit" variant="primary" size="md" fullWidth disabled={saving}>
                            {saving ? "저장 중..." : "저장하기"}
                        </Button>
                        <Button type="button" variant="secondary" size="md" onClick={handleCancelEdit} disabled={saving}>
                            취소
                        </Button>
                    </>
                ) : (
                    <Button type="button" variant="primary" size="md" fullWidth onClick={handleStartEdit}>
                        정보 수정하기
                    </Button>
                )}
            </div>
        </form>
    );
}
