import type { DiabetesType, Gender, Therapy } from '../../api/types';

export const diabetesNames = {
  pt: { type_1: 'Tipo 1', type_2: 'Tipo 2', gestational: 'Gestacional', lada: 'LADA', mody: 'MODY' } satisfies Record<DiabetesType, string>,
  en: { type_1: 'Type 1', type_2: 'Type 2', gestational: 'Gestational', lada: 'LADA', mody: 'MODY' } satisfies Record<DiabetesType, string>,
};

export const therapyNames = {
  pt: { multiple_daily_injections: 'Injeções de insulina', insulin_pump: 'Bomba de insulina', oral_medication: 'Comprimidos', diet_only: 'Só alimentação' } satisfies Record<Therapy, string>,
  en: { multiple_daily_injections: 'Insulin injections', insulin_pump: 'Insulin pump', oral_medication: 'Tablets', diet_only: 'Diet only' } satisfies Record<Therapy, string>,
};

export const genderNames = {
  pt: { female: 'Feminino', male: 'Masculino', other: 'Outro', undisclosed: 'Prefiro não dizer' } satisfies Record<Gender, string>,
  en: { female: 'Female', male: 'Male', other: 'Other', undisclosed: 'Prefer not to say' } satisfies Record<Gender, string>,
};

/** 'Tipo 1' is 'tipo 1' in the middle of a sentence; LADA and MODY keep their capitals. */
export const inSentence = (name: string): string => (name === name.toUpperCase() ? name : name.toLowerCase());
