// 화면 아래 토스트(화면 설계서 1.2 성공 상태). 4초 뒤 사라지고, 되돌릴 수 있는 동작은 "되돌리기"를 둔다.

export interface Toast {
  id: number
  message: string
  undo?: () => void
}

let nextId = 1

export function useToast() {
  const toasts = useState<Toast[]>('toasts', () => [])

  function dismiss(id: number) {
    toasts.value = toasts.value.filter((t) => t.id !== id)
  }

  function show(message: string, undo?: () => void) {
    const toast = { id: nextId++, message, undo }
    toasts.value = [...toasts.value.slice(-2), toast]
    setTimeout(() => dismiss(toast.id), 4000)
  }

  return { toasts, show, dismiss }
}
