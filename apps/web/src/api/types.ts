// Short names for the types of the contract. The types themselves are generated
// (schema.d.ts), so a change in the API shows up here as a compile error.
import type { components } from './schema';

type Schemas = components['schemas'];

export type ApiErrorBody = Schemas['Error'];
export type ErrorDetail = Schemas['ErrorDetail'];

export type Session = Schemas['Session'];
export type Me = Schemas['Me'];
export type ProfileType = Schemas['ProfileType'];
export type Consent = Schemas['Consent'];
export type ConsentType = Schemas['ConsentType'];
export type Health = Schemas['Health'];

export type Patient = Schemas['Patient'];
export type PatientCreate = Schemas['PatientCreate'];
export type PatientUpdate = Schemas['PatientUpdate'];
export type DiabetesType = Schemas['DiabetesType'];
export type Therapy = Schemas['Therapy'];
export type Gender = Schemas['Gender'];

export type GlucoseReading = Schemas['GlucoseReading'];
export type GlucoseReadingPage = Schemas['GlucoseReadingPage'];
export type GlucoseTrend = Schemas['GlucoseTrend'];
export type GlucoseSeries = Schemas['GlucoseSeries'];
export type GlucoseSeriesPoint = Schemas['GlucoseSeriesPoint'];
export type GlucoseLimits = Schemas['GlucoseLimits'];
export type GlucoseSnapshot = Schemas['GlucoseSnapshot'];
export type GlucoseRangeStatus = Schemas['GlucoseRangeStatus'];
export type GlucosePrediction = Schemas['GlucosePrediction'];
export type GlucoseStats = Schemas['GlucoseStats'];
export type HeartRateSample = Schemas['HeartRateSample'];

export type Alert = Schemas['Alert'];
export type AlertPage = Schemas['AlertPage'];
export type AlertType = Schemas['AlertType'];
export type Device = Schemas['Device'];
export type DeviceList = Schemas['DeviceList'];
export type DeviceCreate = Schemas['DeviceCreate'];
export type NightscoutSecret = Schemas['NightscoutSecret'];

export type Meal = Schemas['Meal'];
export type MealItem = Schemas['MealItem'];
export type MealList = Schemas['MealList'];
export type MealCreate = Schemas['MealCreate'];
export type MealType = Schemas['MealType'];
export type Food = Schemas['Food'];
export type FoodList = Schemas['FoodList'];
export type FoodServing = Schemas['FoodServing'];
export type InsulinLog = Schemas['InsulinLog'];
export type InsulinLogCreate = Schemas['InsulinLogCreate'];
export type InsulinLogList = Schemas['InsulinLogList'];
export type InsulinType = Schemas['InsulinType'];
export type Activity = Schemas['Activity'];
export type ActivityCreate = Schemas['ActivityCreate'];
export type ActivityList = Schemas['ActivityList'];
export type ActivityIntensity = Schemas['ActivityIntensity'];
export type ManualGlucoseReadingCreate = Schemas['ManualGlucoseReadingCreate'];

export type ClinicalReport = Schemas['ClinicalReport'];
export type ReportPage = Schemas['ReportPage'];
export type ReportCreate = Schemas['ReportCreate'];

export type CarePermission = Schemas['CarePermission'];
export type CareInvite = Schemas['CareInvite'];
export type CareInviteCreate = Schemas['CareInviteCreate'];
export type CareInviteList = Schemas['CareInviteList'];
export type AcceptedCareInvite = Schemas['AcceptedCareInvite'];
export type CareTeam = Schemas['CareTeam'];
export type CaregiverLink = Schemas['CaregiverLink'];
export type ClinicianAssignment = Schemas['ClinicianAssignment'];
export type FollowedPatient = Schemas['FollowedPatient'];
export type FollowedPatientList = Schemas['FollowedPatientList'];
export type CaregivingAlert = Schemas['CaregivingAlert'];
export type CaregivingAlertPage = Schemas['CaregivingAlertPage'];
export type PatientDashboard = Schemas['PatientDashboard'];
export type ClinicianPatient = Schemas['ClinicianPatient'];
export type ClinicianPatientList = Schemas['ClinicianPatientList'];
export type ClinicalRecord = Schemas['ClinicalRecord'];
export type ClinicalNotes = Schemas['ClinicalNotes'];

export type EmergencyContact = Schemas['EmergencyContact'];
export type EmergencyContactCreate = Schemas['EmergencyContactCreate'];
export type EmergencyContactList = Schemas['EmergencyContactList'];
export type License = Schemas['License'];
export type IrisInsight = Schemas['IrisInsight'];
export type IrisMessage = Schemas['IrisMessage'];
