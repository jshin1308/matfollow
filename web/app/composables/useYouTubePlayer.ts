// 관리자 근거 등록의 플레이어 제어(화면 설계서 ADM-11 "지금 장면 넣기").
// YouTube IFrame Player API로 이미 그린 iframe(enablejsapi=1)을 감싸 재생 위치를 읽는다.
// https://developers.google.com/youtube/iframe_api_reference

interface YouTubePlayer {
  getCurrentTime(): number
  seekTo(seconds: number, allowSeekAhead: boolean): void
}

interface YouTubeNamespace {
  Player: new (element: HTMLIFrameElement) => YouTubePlayer
}

declare global {
  interface Window {
    YT?: YouTubeNamespace
    onYouTubeIframeAPIReady?: () => void
  }
}

let apiPromise: Promise<YouTubeNamespace> | null = null

function loadApi(): Promise<YouTubeNamespace> {
  if (window.YT?.Player) return Promise.resolve(window.YT)
  apiPromise ??= new Promise((resolve, reject) => {
    const previous = window.onYouTubeIframeAPIReady
    window.onYouTubeIframeAPIReady = () => {
      previous?.()
      if (window.YT) resolve(window.YT)
    }
    const script = document.createElement('script')
    script.src = 'https://www.youtube.com/iframe_api'
    script.async = true
    script.onerror = () => {
      apiPromise = null
      reject(new Error('YouTube IFrame API를 불러오지 못했어요.'))
    }
    document.head.appendChild(script)
  })
  return apiPromise
}

/** iframe을 플레이어로 감싼다. 재생 위치를 못 읽으면(차단·로드 실패) null을 돌려준다. */
export function useYouTubePlayer(frame: Ref<HTMLIFrameElement | null>) {
  let player: YouTubePlayer | null = null

  watch(
    frame,
    async (element) => {
      // 이전 iframe은 Vue가 지운다. 플레이어의 destroy()는 iframe까지 지우므로 부르지 않고 참조만 놓는다.
      player = null
      if (!element) return
      try {
        const api = await loadApi()
        if (frame.value === element) player = new api.Player(element)
      } catch {
        player = null
      }
    },
    { flush: 'post' },
  )

  onBeforeUnmount(() => {
    player = null
  })

  return {
    currentTime(): number | null {
      try {
        return player ? Math.floor(player.getCurrentTime()) : null
      } catch {
        return null
      }
    },
    seek(seconds: number) {
      player?.seekTo(seconds, true)
    },
  }
}
