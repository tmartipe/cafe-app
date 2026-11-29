import { useEffect, useRef, useState } from "react";
import { strings } from "../strings";

/** API del navegador para leer códigos (Chrome, Edge y Android). No está en los tipos de TypeScript. */
type DetectedBarcode = { rawValue: string };
type BarcodeDetectorInstance = { detect(source: HTMLVideoElement): Promise<DetectedBarcode[]> };
type BarcodeDetectorConstructor = new (options: { formats: string[] }) => BarcodeDetectorInstance;

function barcodeDetector(): BarcodeDetectorConstructor | undefined {
  return (globalThis as { BarcodeDetector?: BarcodeDetectorConstructor }).BarcodeDetector;
}

export function isCameraScanSupported(): boolean {
  return barcodeDetector() !== undefined && typeof navigator !== "undefined" && !!navigator.mediaDevices?.getUserMedia;
}

/** Escaneo con la cámara de la tablet o la PC: busca un QR cada 300 ms y avisa el primero que lee. */
export function CameraScanner({ onCode }: { onCode: (code: string) => void }) {
  const videoRef = useRef<HTMLVideoElement>(null);
  const onCodeRef = useRef(onCode);
  const [error, setError] = useState(false);

  useEffect(() => {
    onCodeRef.current = onCode;
  }, [onCode]);

  useEffect(() => {
    const Detector = barcodeDetector();
    if (!Detector) return;
    const detector = new Detector({ formats: ["qr_code"] });
    let stream: MediaStream | undefined;
    let timer: ReturnType<typeof setInterval> | undefined;
    let done = false;

    navigator.mediaDevices
      .getUserMedia({ video: { facingMode: "environment" } })
      .then((media) => {
        stream = media;
        const video = videoRef.current;
        if (!video || done) return;
        video.srcObject = media;
        void video.play();
        timer = setInterval(() => {
          if (video.readyState < 2) return;
          detector
            .detect(video)
            .then((codes) => {
              const first = codes[0];
              if (first && !done) {
                done = true;
                onCodeRef.current(first.rawValue);
              }
            })
            .catch(() => undefined);
        }, 300);
      })
      .catch(() => setError(true));

    return () => {
      done = true;
      if (timer) clearInterval(timer);
      stream?.getTracks().forEach((track) => track.stop());
    };
  }, []);

  if (error) return <p role="alert" className="login__error">{strings.cajaCameraError}</p>;
  return <video ref={videoRef} className="caja__camera" muted playsInline />;
}
