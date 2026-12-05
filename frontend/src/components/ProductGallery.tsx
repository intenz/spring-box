"use client";

import { Play } from "lucide-react";
import { useState } from "react";
import { ProductMediaItem } from "@/lib/api";

export function ProductGallery({
  title,
  media,
}: {
  title: string;
  media: ProductMediaItem[];
}) {
  const [selectedIndex, setSelectedIndex] = useState(0);

  if (!media || media.length === 0) {
    return (
      <div className="aspect-square w-full rounded-xl bg-gray-100 border border-gray-200 flex items-center justify-center text-gray-400 text-sm">
        Немає фото
      </div>
    );
  }

  const active = media[selectedIndex] ?? media[0];

  return (
    <div className="space-y-3">
      <div className="aspect-square w-full rounded-xl bg-white border border-gray-200 overflow-hidden flex items-center justify-center">
        {active.mediaType === "VIDEO" ? (
          <video
            src={active.url}
            controls
            className="w-full h-full object-contain bg-black"
          />
        ) : (
          <img
            src={active.url}
            alt={title}
            className="w-full h-full object-contain p-4"
          />
        )}
      </div>

      {media.length > 1 && (
        <div className="flex gap-2 overflow-x-auto pb-1">
          {media.map((item, idx) => (
            <button
              key={item.id}
              type="button"
              onClick={() => setSelectedIndex(idx)}
              className={`relative w-16 h-16 shrink-0 rounded-lg border overflow-hidden bg-white ${
                idx === selectedIndex
                  ? "border-[#00a046] ring-2 ring-[#00a046]/30"
                  : "border-gray-200 hover:border-gray-400"
              }`}
            >
              {item.mediaType === "VIDEO" ? (
                <div className="w-full h-full bg-gray-900 text-white flex items-center justify-center">
                  <Play className="w-5 h-5" />
                </div>
              ) : (
                <img
                  src={item.url}
                  alt={`${title} ${idx + 1}`}
                  className="w-full h-full object-cover"
                />
              )}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
