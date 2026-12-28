// 배송지 타입과 휴대폰 번호 표시 규칙. 주소는 저장소(local/session)·주소창·콘솔에 남기지 않는다
export type Address = {
    addressId: number;
    label: string | null;
    recipientName: string;
    phoneNumber: string;
    zipCode: string;
    address1: string;
    address2: string | null;
    isDefault: boolean;
};

export type ShippingInfo = {
    recipientName: string;
    phoneNumber: string;
    zipCode: string;
    address1: string;
    address2: string | null;
    deliveryRequest: string | null;
};

// 붙여넣기·자동 완성으로 들어온 "+82 10-..." 도 010 으로 시작하는 숫자만 남긴다
export function toPhoneDigits(value: string): string {
    const national = value.replace(/^\s*\+82[\s-]*0?/, "0");
    return national.replace(/\D/g, "").slice(0, 11);
}

export function formatPhone(digits: string): string {
    if (digits.length <= 3) return digits;
    if (digits.length <= 7) return `${digits.slice(0, 3)}-${digits.slice(3)}`;
    return `${digits.slice(0, 3)}-${digits.slice(3, 7)}-${digits.slice(7)}`;
}
