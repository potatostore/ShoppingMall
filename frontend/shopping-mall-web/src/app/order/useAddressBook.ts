'use client';

import { useCallback, useEffect, useState } from "react";
import { CLIENT_API_URL, authFetch } from "@/lib/api";
import type { Address } from "@/lib/address";

export const ADDRESS_API_URL = `${CLIENT_API_URL}/users/me/addresses`;

type LoadResult =
    | { status: "ready"; addresses: Address[] }
    | { status: "unauthorized" }
    | { status: "error" };

export type AddressView =
    | { type: "card" }
    | { type: "list" }
    | { type: "new" }
    | { type: "edit"; address: Address };

async function fetchAddresses(): Promise<LoadResult> {
    try {
        const response = await authFetch(ADDRESS_API_URL, { cache: "no-store" });
        if (response.status === 401) return { status: "unauthorized" };
        if (!response.ok) return { status: "error" };
        const { data } = await response.json();
        return { status: "ready", addresses: data };
    } catch {
        return { status: "error" };
    }
}

// 주문서의 배송지 상태. 화면(AddressSection)과 결제 버튼(order/page)이 같이 쓴다
export function useAddressBook() {
    const [status, setStatus] = useState<LoadResult["status"] | "loading">("loading");
    const [addresses, setAddresses] = useState<Address[]>([]);
    const [selectedId, setSelectedId] = useState<number | null>(null);
    const [requestedView, setView] = useState<AddressView>({ type: "card" });
    const [notice, setNotice] = useState<string | null>(null);
    const [deliveryOption, setDeliveryOption] = useState<string>("");
    const [deliveryText, setDeliveryText] = useState<string>("");

    const apply = useCallback((result: LoadResult, fallback: "default" | "none") => {
        setStatus(result.status);
        if (result.status !== "ready") return null;

        const list = result.addresses;
        const fallbackId = fallback === "default" ? (list.find((a) => a.isDefault) ?? list[0])?.addressId : undefined;
        setAddresses(list);
        setSelectedId((current) => (list.some((a) => a.addressId === current) ? current : (fallbackId ?? null)));
        return list;
    }, []);

    // fallback: 고른 배송지가 목록에서 사라졌을 때 기본 배송지를 대신 고를지(default), 다시 고르게 할지(none)
    const reload = useCallback(
        async (fallback: "default" | "none") => apply(await fetchAddresses(), fallback),
        [apply]
    );

    useEffect(() => {
        let cancelled = false;
        fetchAddresses().then((result) => {
            if (!cancelled) apply(result, "default");
        });
        return () => {
            cancelled = true;
        };
    }, [apply]);

    // 배송지가 하나도 없으면 입력 폼을 바로 펼친다
    const view: AddressView = status === "ready" && addresses.length === 0 ? { type: "new" } : requestedView;
    const selected = status === "ready" ? (addresses.find((a) => a.addressId === selectedId) ?? null) : null;

    const select = (addressId: number) => {
        setSelectedId(addressId);
        setNotice(null);
        setView({ type: "card" });
    };

    // 결제를 막는 이유. null 이면 결제할 수 있다
    const blockedReason =
        status === "loading"
            ? "배송지를 불러오는 중..."
            : view.type === "new" || view.type === "edit"
              ? "배송지를 저장해 주세요"
              : selected
                ? null
                : "배송지를 선택해 주세요";

    const deliveryRequest = (deliveryOption === "custom" ? deliveryText.trim() : deliveryOption) || undefined;

    return {
        status,
        addresses,
        selected,
        view,
        setView,
        notice,
        setNotice,
        select,
        reload,
        retry: () => {
            setStatus("loading");
            reload("default");
        },
        blockedReason,
        deliveryOption,
        setDeliveryOption,
        deliveryText,
        setDeliveryText,
        deliveryRequest,
    };
}

export type AddressBook = ReturnType<typeof useAddressBook>;
