"use client";

import Link from "next/link";
import { Check, Loader2, ShoppingCart } from "lucide-react";
import { ProductItem } from "@/lib/api";

interface ProductCardProps {
  product: ProductItem;
  isAdding: boolean;
  isAdded: boolean;
  onAddToCart: (productId: string) => void;
}

export function ProductCard({
  product,
  isAdding,
  isAdded,
  onAddToCart,
}: ProductCardProps) {
  const mainPhoto = product.media.find((m) => m.isMain) ?? product.media[0];

  return (
    <div className="bg-white rounded-xl border border-gray-200 overflow-hidden hover:shadow-md transition-shadow flex flex-col">
      <Link
        href={`/products/${product.id}`}
        className="aspect-[4/3] bg-gray-50 flex items-center justify-center overflow-hidden"
      >
        {mainPhoto ? (
          <img
            src={mainPhoto.url}
            alt={product.title}
            className="w-full h-full object-cover"
          />
        ) : (
          <span className="text-xs text-gray-400">Без фото</span>
        )}
      </Link>
      <div className="p-4 flex flex-col flex-1 justify-between gap-2">
        <div>
          <Link
            href={`/products/${product.id}`}
            className="text-sm font-medium text-gray-900 hover:text-[#00a046] line-clamp-2"
          >
            {product.title}
          </Link>
          {product.media.length > 1 && (
            <span className="text-xs text-gray-400">
              {product.media.length} фото/відео
            </span>
          )}
        </div>
        <div className="flex items-center justify-between pt-2 gap-2">
          <div>
            <span className="text-lg font-bold text-gray-900 block">
              {product.price.toLocaleString("uk-UA")} ₴
            </span>
            <span className="text-xs text-[#00a046]">
              {product.stockQuantity > 0 ? "Є в наявності" : "Немає"}
            </span>
          </div>
          <button
            type="button"
            disabled={product.stockQuantity <= 0 || isAdding}
            onClick={() => onAddToCart(product.id)}
            className={`px-3 py-1.5 rounded-lg text-white text-xs font-medium flex items-center gap-1.5 disabled:opacity-50 transition-colors ${
              isAdded ? "bg-emerald-700" : "bg-[#00a046] hover:bg-[#008a3c]"
            }`}
          >
            {isAdding ? (
              <>
                <Loader2 className="w-3.5 h-3.5 animate-spin" />
                Додаємо...
              </>
            ) : isAdded ? (
              <>
                <Check className="w-3.5 h-3.5" />
                Додано
              </>
            ) : (
              <>
                <ShoppingCart className="w-3.5 h-3.5" />
                Купити
              </>
            )}
          </button>
        </div>
      </div>
    </div>
  );
}
