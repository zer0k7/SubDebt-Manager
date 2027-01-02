import { useEffect, useState } from 'react';
import { CATEGORY_DEFAULT, CATEGORY_FALLBACK, CATEGORY_SUGGEST_DELAY, CategoryDefinition } from '../constants/categories';
import { predictCategory } from '../utils/smartCategorizer';

export function useSpendingCategory(title: string, categories: CategoryDefinition[]) {
  const [manual, chooseCategory] = useState<string>();
  const [receipt, suggestReceiptCategory] = useState<string>();
  const [prediction, setPrediction] = useState<{ title: string; name: string }>();
  const selected = categories.find(item => item.name === manual);
  const suggested = categories.find(item => item.name === receipt) ??
    categories.find(item => prediction?.title === title && item.name === prediction.name);

  useEffect(() => {
    if (selected || receipt || title.trim().length < 3) return;
    let active = true;
    const timer = setTimeout(async () => {
      const match = await predictCategory(title, categories);
      if (active) setPrediction(match ? { title, name: match.name } : undefined);
    }, CATEGORY_SUGGEST_DELAY);
    return () => {
      active = false;
      clearTimeout(timer);
    };
  }, [title, categories, selected, receipt]);

  const fallback = categories.find(item => item.name === CATEGORY_DEFAULT.name) ?? categories[0] ?? CATEGORY_FALLBACK;
  return {
    category: (selected ?? suggested ?? fallback).name,
    isAutoSuggested: !selected && !!suggested,
    chooseCategory,
    suggestReceiptCategory,
  };
}
