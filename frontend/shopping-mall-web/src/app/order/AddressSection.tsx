'use client';

import { useState } from "react";
import { authFetch } from "@/lib/api";
import { formatPhone, type Address } from "@/lib/address";
import { MESSAGES } from "@/lib/messages";
import FormField from "../components/FormField";
import Button from "../components/ui/Button";
import EmptyState from "../components/ui/EmptyState";
import StatusBanner from "../components/ui/StatusBanner";
import AddressForm from "./AddressForm";
import { ADDRESS_API_URL, type AddressBook } from "./useAddressBook";

function AddressSummary({ address }: { address: Address }) {
    return (
        <div className="min-w-0 break-keep wrap-anywhere">
            <p className="flex flex-wrap items-center gap-2 text-[15px] font-medium leading-[22px] text-ink">
                <span>{address.recipientName}</span>
                {address.label && <span className="text-[13px] font-normal text-ink-secondary">{address.label}</span>}
                {address.isDefault && (
                    <span className="border border-ink px-2 py-0.5 text-xs font-medium text-ink">기본</span>
                )}
            </p>
            <p className="mt-1 text-[13px] leading-5 tabular-nums text-ink-secondary">
                {formatPhone(address.phoneNumber)}
            </p>
            <p className="mt-0.5 text-sm leading-5 text-ink-secondary">
                ({address.zipCode}) {address.address1} {address.address2}
            </p>
        </div>
    );
}

export default function AddressSection({ book }: { book: AddressBook }) {
    const { status, addresses, selected, view } = book;
    const [confirmingId, setConfirmingId] = useState<number | null>(null);
    const [busy, setBusy] = useState<boolean>(false);

    const change = async (path: string, method: "PATCH" | "DELETE") => {
        setBusy(true);
        book.setNotice(null);
        try {
            const response = await authFetch(`${ADDRESS_API_URL}/${path}`, { method });
            if (response.ok) {
                await book.reload("default");
            } else if (response.status === 404) {
                await book.reload("none");
                book.setNotice(MESSAGES.addressNotFound);
            } else {
                book.setNotice(
                    response.status === 401
                        ? MESSAGES.sessionExpired
                        : "배송지를 바꾸지 못했습니다. 잠시 후 다시 시도해 주세요."
                );
            }
        } catch {
            book.setNotice(MESSAGES.network);
        } finally {
            setBusy(false);
            setConfirmingId(null);
        }
    };

    return (
        <section id="address-section" aria-label="받는 곳" className="scroll-mt-20">
            <div className="mb-3 flex min-h-11 items-end justify-between gap-4">
                <h2 className="font-display text-[28px] font-normal leading-[1.15] text-ink">받는 곳</h2>
                {status === "ready" && view.type === "card" && selected && (
                    <button
                        type="button"
                        onClick={() => book.setView({ type: "list" })}
                        className="-mr-2.5 inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-2.5 text-sm text-ink underline underline-offset-4 transition-opacity hover:opacity-70"
                    >
                        변경
                    </button>
                )}
            </div>

            <div className="space-y-4">
                {book.notice && <StatusBanner tone="error">{book.notice}</StatusBanner>}

                {status === "loading" && (
                    <div
                        role="status"
                        aria-label="배송지를 불러오는 중"
                        className="h-24 animate-pulse bg-surface"
                    />
                )}

                {status === "unauthorized" && (
                    <EmptyState
                        title="로그인이 필요합니다."
                        description="배송지를 선택하려면 로그인해 주세요."
                        actionHref="/login?next=%2Forder"
                        actionLabel="로그인하러 가기"
                    />
                )}

                {status === "error" && (
                    <StatusBanner
                        tone="error"
                        action={
                            <Button variant="secondary" onClick={book.retry}>
                                다시 시도
                            </Button>
                        }
                    >
                        배송지를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.
                    </StatusBanner>
                )}

                {status === "ready" && (
                    <>
                        {view.type === "card" &&
                            (selected ? (
                                <div className="border-b border-line pb-4 pt-1">
                                    <AddressSummary address={selected} />
                                </div>
                            ) : (
                                <div className="flex flex-wrap items-center justify-between gap-3 border-b border-line pb-4 pt-1">
                                    <p className="text-sm text-ink">배송지를 선택해 주세요.</p>
                                    <button
                                        type="button"
                                        onClick={() => book.setView({ type: "list" })}
                                        className="inline-flex h-11 cursor-pointer items-center justify-center border border-ink bg-background px-4 text-sm font-medium text-ink transition-colors hover:bg-surface"
                                    >
                                        배송지 고르기
                                    </button>
                                </div>
                            ))}

                        {view.type === "list" && (
                            <div>
                                <ul className="divide-y divide-line border-y border-line">
                                    {addresses.map((address) => (
                                        <li key={address.addressId} className="py-4">
                                            <AddressSummary address={address} />
                                            <div className="mt-3 flex flex-wrap items-center gap-2">
                                                <button
                                                    type="button"
                                                    onClick={() => book.select(address.addressId)}
                                                    disabled={busy}
                                                    className="inline-flex h-11 min-w-11 cursor-pointer items-center justify-center border border-ink bg-background px-4 text-sm font-medium text-ink transition-colors hover:bg-surface disabled:cursor-not-allowed disabled:opacity-45"
                                                >
                                                    {selected?.addressId === address.addressId ? "선택됨" : "선택"}
                                                </button>
                                                <button
                                                    type="button"
                                                    onClick={() => book.setView({ type: "edit", address })}
                                                    disabled={busy}
                                                    className="inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-2.5 text-sm text-ink underline underline-offset-4 hover:opacity-70 disabled:cursor-not-allowed disabled:opacity-45"
                                                >
                                                    수정
                                                </button>
                                                {!address.isDefault && (
                                                    <button
                                                        type="button"
                                                        onClick={() => change(`${address.addressId}/default`, "PATCH")}
                                                        disabled={busy}
                                                        className="inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-2.5 text-sm text-ink-secondary underline underline-offset-4 hover:text-ink disabled:cursor-not-allowed disabled:opacity-45"
                                                    >
                                                        기본으로 지정
                                                    </button>
                                                )}
                                                {confirmingId === address.addressId ? (
                                                    <>
                                                        <button
                                                            type="button"
                                                            onClick={() => change(String(address.addressId), "DELETE")}
                                                            disabled={busy}
                                                            className="inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-2.5 text-sm font-medium text-danger underline underline-offset-4 hover:opacity-70 disabled:cursor-not-allowed disabled:opacity-45"
                                                        >
                                                            삭제 확정
                                                        </button>
                                                        <button
                                                            type="button"
                                                            onClick={() => setConfirmingId(null)}
                                                            disabled={busy}
                                                            className="inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-2.5 text-sm text-ink-secondary underline underline-offset-4 hover:text-ink disabled:cursor-not-allowed disabled:opacity-45"
                                                        >
                                                            그대로 두기
                                                        </button>
                                                    </>
                                                ) : (
                                                    <button
                                                        type="button"
                                                        onClick={() => setConfirmingId(address.addressId)}
                                                        disabled={busy}
                                                        className="inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-2.5 text-sm text-ink-secondary underline underline-offset-4 hover:text-ink disabled:cursor-not-allowed disabled:opacity-45"
                                                    >
                                                        삭제
                                                    </button>
                                                )}
                                            </div>
                                        </li>
                                    ))}
                                </ul>
                                <div className="mt-3 flex items-center gap-3">
                                    <button
                                        type="button"
                                        onClick={() => book.setView({ type: "new" })}
                                        className="inline-flex h-11 flex-1 cursor-pointer items-center justify-center border border-ink bg-background px-5 text-sm font-medium text-ink transition-colors hover:bg-surface"
                                    >
                                        새 배송지 추가
                                    </button>
                                    <button
                                        type="button"
                                        onClick={() => book.setView({ type: "card" })}
                                        className="inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-3 text-sm text-ink-secondary underline underline-offset-4 hover:text-ink"
                                    >
                                        목록 닫기
                                    </button>
                                </div>
                            </div>
                        )}

                        {(view.type === "new" || view.type === "edit") && (
                            <AddressForm
                                key={view.type === "edit" ? view.address.addressId : "new"}
                                address={view.type === "edit" ? view.address : undefined}
                                addressCount={addresses.length}
                                onSaved={async (saved) => {
                                    await book.reload("default");
                                    if (view.type === "new") book.select(saved.addressId);
                                    else book.setView({ type: "list" });
                                }}
                                onNotFound={async () => {
                                    await book.reload("none");
                                    book.setNotice(MESSAGES.addressNotFound);
                                    book.setView({ type: "list" });
                                }}
                                onCancel={addresses.length > 0 ? () => book.setView({ type: "list" }) : undefined}
                            />
                        )}

                        <div className="flex flex-col pt-1">
                            <label htmlFor="delivery-request" className="text-xs leading-[18px] text-ink-secondary">
                                배송 요청사항
                            </label>
                            <select
                                id="delivery-request"
                                value={book.deliveryOption}
                                onChange={(e) => book.setDeliveryOption(e.target.value)}
                                className="h-11 w-full rounded-none border-0 border-b border-ink bg-transparent px-0 text-base text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ink"
                            >
                                <option value="">없음</option>
                                <option value="문 앞">문 앞</option>
                                <option value="경비실">경비실</option>
                                <option value="custom">직접 입력</option>
                            </select>
                        </div>
                        {book.deliveryOption === "custom" && (
                            <FormField
                                id="delivery-text"
                                label="요청사항 입력"
                                placeholder="도착 전에 연락해 주세요"
                                maxLength={100}
                                value={book.deliveryText}
                                onChange={(e) => book.setDeliveryText(e.target.value)}
                            />
                        )}
                    </>
                )}
            </div>
        </section>
    );
}
