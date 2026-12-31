/** The names of an enum of the API as the options of a field: `optionsOf({ type_1: 'Tipo 1', … })`. */
export const optionsOf = <T extends string>(names: Record<T, string>) => (Object.keys(names) as T[]).map((value) => ({ value, label: names[value] }));
