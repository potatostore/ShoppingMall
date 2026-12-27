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
            <p className="flex flex-wrap items-center gap-2 text-sm font-medium text-ink">
                <span>{address.recipientName}</span>
                {address.label && <span className="font-normal text-ink-secondary">{address.label}</span>}
                {address.isDefault && <span className="border border-ink px-2 py-0.5 text-xs">기본</span>}
            </p>
            <p className="mt-1 text-sm tabular-nums text-ink-secondary">{formatPhone(address.phoneNumber)}</p>
            <p className="mt-1 text-sm text-ink-secondary">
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
        <section id="address-section" aria-label="배송지" className="scroll-mt-20">
            <div className="mb-2 flex min-h-11 items-center justify-between gap-4">
                <h2 className="text-xs text-ink-muted">배송지</h2>
                {status === "ready" && view.type === "card" && selected && (
                    <Button variant="ghost" className="-mr-5 underline underline-offset-4" onClick={() => book.setView({ type: "list" })}>
                        변경
                    </Button>
                )}
            </div>

            <div className="space-y-4">
                {book.notice && <StatusBanner tone="error">{book.notice}</StatusBanner>}

                {status === "loading" && (
                    <div role="status" aria-label="배송지를 불러오는 중" className="h-28 animate-pulse border border-line bg-surface" />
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
                    <StatusBanner tone="error" action={<Button variant="secondary" onClick={book.retry}>다시 시도</Button>}>
                        배송지를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.
                    </StatusBanner>
                )}

                {status === "ready" && (
                    <>
                        {view.type === "card" &&
                            (selected ? (
                                <div className="border border-line p-4">
                                    <AddressSummary address={selected} />
                                </div>
                            ) : (
                                <div className="flex flex-wrap items-center justify-between gap-3 border border-line p-4">
                                    <p className="text-sm text-ink">배송지를 선택해 주세요.</p>
                                    <Button variant="secondary" onClick={() => book.setView({ type: "list" })}>
                                        배송지 고르기
                                    </Button>
                                </div>
                            ))}

                        {view.type === "list" && (
                            <div>
                                <ul className="divide-y divide-line border-y border-line">
                                    {addresses.map((address) => (
                                        <li key={address.addressId} className="py-4">
                                            <AddressSummary address={address} />
                                            <div className="mt-3 flex flex-wrap gap-2">
                                                <Button
                                                    variant="secondary"
                                                    size="sm"
                                                    className="min-h-11"
                                                    onClick={() => book.select(address.addressId)}
                                                    disabled={busy}
                                                >
                                                    {selected?.addressId === address.addressId ? "선택됨" : "선택"}
                                                </Button>
                                                <Button
                                                    variant="ghost"
                                                    size="sm"
                                                    className="min-h-11"
                                                    onClick={() => book.setView({ type: "edit", address })}
                                                    disabled={busy}
                                                >
                                                    수정
                                                </Button>
                                                {!address.isDefault && (
                                                    <Button
                                                        variant="ghost"
                                                        size="sm"
                                                        className="min-h-11"
                                                        onClick={() => change(`${address.addressId}/default`, "PATCH")}
                                                        disabled={busy}
                                                    >
                                                        기본으로 지정
                                                    </Button>
                                                )}
                                                {confirmingId === address.addressId ? (
                                                    <>
                                                        <Button
                                                            variant="danger"
                                                            size="sm"
                                                            className="min-h-11"
                                                            onClick={() => change(String(address.addressId), "DELETE")}
                                                            disabled={busy}
                                                        >
                                                            삭제 확정
                                                        </Button>
                                                        <Button
                                                            variant="ghost"
                                                            size="sm"
                                                            className="min-h-11"
                                                            onClick={() => setConfirmingId(null)}
                                                            disabled={busy}
                                                        >
                                                            그대로 두기
                                                        </Button>
                                                    </>
                                                ) : (
                                                    <Button
                                                        variant="ghost"
                                                        size="sm"
                                                        className="min-h-11"
                                                        onClick={() => setConfirmingId(address.addressId)}
                                                        disabled={busy}
                                                    >
                                                        삭제
                                                    </Button>
                                                )}
                                            </div>
                                        </li>
                                    ))}
                                </ul>
                                <div className="mt-3 flex gap-2">
                                    <Button variant="secondary" className="flex-1" onClick={() => book.setView({ type: "new" })}>
                                        새 배송지 추가
                                    </Button>
                                    <Button variant="ghost" onClick={() => book.setView({ type: "card" })}>
                                        목록 닫기
                                    </Button>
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

                        <div className="flex flex-col gap-1.5">
                            <label htmlFor="delivery-request" className="text-xs font-medium tracking-tight text-ink">
                                배송 요청사항
                            </label>
                            <select
                                id="delivery-request"
                                value={book.deliveryOption}
                                onChange={(e) => book.setDeliveryOption(e.target.value)}
                                className="h-11 border border-line bg-background px-3 text-base text-ink focus:border-line-strong focus:outline-2 focus:outline-offset-[-1px] focus:outline-ink sm:text-sm"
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
