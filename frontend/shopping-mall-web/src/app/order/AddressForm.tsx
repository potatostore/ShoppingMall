'use client';

import { useState, type ChangeEvent, type FormEvent } from "react";
import { authFetch } from "@/lib/api";
import { formatPhone, toPhoneDigits, type Address } from "@/lib/address";
import { MESSAGES } from "@/lib/messages";
import FormField from "../components/FormField";
import Button from "../components/ui/Button";
import StatusBanner from "../components/ui/StatusBanner";
import PostcodeSearch from "./PostcodeSearch";
import { ADDRESS_API_URL } from "./useAddressBook";

const ADDRESS_LIMIT = 10;
const CHECKED_FIELDS = ["recipientName", "phoneNumber", "zipCode", "address1"] as const;

type Errors = Partial<Record<(typeof CHECKED_FIELDS)[number], string>>;

type AddressFormProps = {
    address?: Address; // 있으면 수정, 없으면 추가
    addressCount: number;
    onSaved: (saved: Address) => Promise<void>;
    onNotFound: () => Promise<void>;
    onCancel?: () => void;
};

export default function AddressForm({ address, addressCount, onSaved, onNotFound, onCancel }: AddressFormProps) {
    const [values, setValues] = useState({
        label: address?.label ?? "",
        recipientName: address?.recipientName ?? "",
        phoneNumber: formatPhone(address?.phoneNumber ?? ""),
        zipCode: address?.zipCode ?? "",
        address1: address?.address1 ?? "",
        address2: address?.address2 ?? "",
        isDefault: false,
    });
    const [errors, setErrors] = useState<Errors>({});
    const [failure, setFailure] = useState<string | null>(null);
    const [submitting, setSubmitting] = useState<boolean>(false);
    const [searching, setSearching] = useState<boolean>(false);
    const [manual, setManual] = useState<boolean>(false); // 우편번호 검색을 못 불러오면 직접 입력

    const update = (patch: Partial<typeof values>) => setValues((current) => ({ ...current, ...patch }));

    const handlePhoneChange = (event: ChangeEvent<HTMLInputElement>) => {
        const input = event.target;
        const digitsBeforeCaret = input.value.slice(0, input.selectionStart ?? input.value.length).replace(/\D/g, "").length;
        const formatted = formatPhone(toPhoneDigits(input.value));

        // 중간을 고칠 때 커서가 끝으로 튀지 않게, 커서 앞 숫자 개수를 유지한다
        let caret = 0;
        for (let seen = 0; caret < formatted.length && seen < digitsBeforeCaret; caret++) {
            if (/\d/.test(formatted[caret])) seen++;
        }
        input.value = formatted;
        input.setSelectionRange(caret, caret);
        update({ phoneNumber: formatted });
    };

    const validate = (): Errors => {
        const found: Errors = {};
        const searchFirst = "우편번호 찾기로 주소를 선택해 주세요.";

        if (!values.recipientName.trim()) found.recipientName = "받는 사람 이름을 입력해 주세요.";
        if (!/^010\d{8}$/.test(toPhoneDigits(values.phoneNumber))) {
            found.phoneNumber = "010으로 시작하는 11자리 번호를 입력해 주세요.";
        }
        if (!/^\d{5}$/.test(values.zipCode)) {
            found.zipCode = manual ? "우편번호 숫자 5자리를 입력해 주세요." : searchFirst;
        }
        if (!values.address1.trim() && (manual || !found.zipCode)) {
            found.address1 = manual ? "주소를 입력해 주세요." : searchFirst;
        }
        return found;
    };

    const handleSubmit = async (event: FormEvent) => {
        event.preventDefault();
        setFailure(null);

        const found = validate();
        setErrors(found);
        const firstInvalid = CHECKED_FIELDS.find((field) => found[field]);
        if (firstInvalid) {
            document.getElementById(`address-${firstInvalid}`)?.focus();
            return;
        }

        const label = values.label.trim();
        const address2 = values.address2.trim();
        const body = {
            recipientName: values.recipientName.trim(),
            phoneNumber: toPhoneDigits(values.phoneNumber),
            zipCode: values.zipCode,
            address1: values.address1.trim(),
            // 수정에서 빈 문자열은 "지우기", 추가에서는 보내지 않는다
            ...(address
                ? { label, address2 }
                : { label: label || undefined, address2: address2 || undefined, isDefault: values.isDefault }),
        };

        setSubmitting(true);
        try {
            const response = await authFetch(address ? `${ADDRESS_API_URL}/${address.addressId}` : ADDRESS_API_URL, {
                method: address ? "PATCH" : "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(body),
            });

            // 서버 문구에는 입력한 값이 섞일 수 있어 콘솔에도 남기지 않는다
            if (response.status === 401) {
                setFailure(MESSAGES.sessionExpired);
            } else if (response.status === 404 && address) {
                await onNotFound();
            } else if (response.status === 400 && !address && addressCount >= ADDRESS_LIMIT) {
                setFailure("배송지를 더 저장할 수 없습니다. 쓰지 않는 배송지를 삭제해 주세요.");
            } else if (!response.ok) {
                setFailure("배송지를 저장하지 못했습니다. 입력한 내용을 확인하고 다시 시도해 주세요.");
            } else {
                const { data } = await response.json();
                await onSaved(data);
            }
        } catch {
            setFailure(MESSAGES.network);
        } finally {
            setSubmitting(false);
        }
    };

    return (
        <form onSubmit={handleSubmit} noValidate className="space-y-4 border border-line p-4">
            <h3 className="text-sm font-semibold text-ink">{address ? "배송지 수정" : "새 배송지"}</h3>

            <FormField
                id="address-label"
                label="배송지 이름 (선택)"
                placeholder="집, 회사"
                maxLength={20}
                value={values.label}
                onChange={(e) => update({ label: e.target.value })}
            />
            <FormField
                id="address-recipientName"
                label="받는 사람"
                autoComplete="name"
                maxLength={50}
                value={values.recipientName}
                error={errors.recipientName}
                onChange={(e) => update({ recipientName: e.target.value })}
            />
            <FormField
                id="address-phoneNumber"
                label="휴대폰 번호"
                type="tel"
                inputMode="tel"
                autoComplete="tel-national"
                placeholder="010-1234-5678"
                value={values.phoneNumber}
                error={errors.phoneNumber}
                onChange={handlePhoneChange}
            />

            <Button variant="secondary" fullWidth onClick={() => setSearching(true)} disabled={searching}>
                우편번호 찾기
            </Button>
            {searching && (
                <PostcodeSearch
                    onSelect={({ zipCode, address1 }) => {
                        update({ zipCode, address1 });
                        setErrors((current) => ({ ...current, zipCode: undefined, address1: undefined }));
                        setSearching(false);
                        document.getElementById("address-address2")?.focus();
                    }}
                    onFail={() => {
                        setManual(true);
                        setSearching(false);
                    }}
                    onClose={() => setSearching(false)}
                />
            )}
            {manual && (
                <StatusBanner>우편번호 검색을 불러오지 못했습니다. 주소를 직접 입력해 주세요.</StatusBanner>
            )}

            <FormField
                id="address-zipCode"
                label="우편번호"
                inputMode="numeric"
                autoComplete="postal-code"
                readOnly={!manual}
                value={values.zipCode}
                error={errors.zipCode}
                onChange={(e) => update({ zipCode: e.target.value.replace(/\D/g, "").slice(0, 5) })}
            />
            <FormField
                id="address-address1"
                label="주소"
                autoComplete="address-line1"
                maxLength={200}
                readOnly={!manual}
                value={values.address1}
                error={errors.address1}
                onChange={(e) => update({ address1: e.target.value })}
            />
            <FormField
                id="address-address2"
                label="상세 주소 (선택)"
                autoComplete="address-line2"
                placeholder="101동 1001호"
                maxLength={100}
                value={values.address2}
                onChange={(e) => update({ address2: e.target.value })}
            />

            {!address && addressCount > 0 && (
                <label className="flex min-h-11 items-center gap-2 text-sm text-ink">
                    <input
                        type="checkbox"
                        className="h-4 w-4 accent-ink"
                        checked={values.isDefault}
                        onChange={(e) => update({ isDefault: e.target.checked })}
                    />
                    기본 배송지로 지정
                </label>
            )}

            {failure && <StatusBanner tone="error">{failure}</StatusBanner>}

            <div className="flex gap-2">
                <Button type="submit" variant="secondary" className="flex-1" disabled={submitting}>
                    {submitting ? "저장 중..." : "배송지 저장"}
                </Button>
                {onCancel && (
                    <Button variant="ghost" onClick={onCancel} disabled={submitting}>
                        닫기
                    </Button>
                )}
            </div>
        </form>
    );
}
