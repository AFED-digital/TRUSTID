package com.afeddigital.trustid.sample

import com.afeddigital.trustid.core.Document
import com.afeddigital.trustid.core.Gender
import com.afeddigital.trustid.core.MyKad
import com.afeddigital.trustid.core.Passport

val Document.fullName: String?
    get() = when (this) {
        is MyKad -> fullName
        is Passport -> fullName
        else -> null
    }

val Document.icNumber: String?
    get() = (this as? MyKad)?.icNumber

val Document.dateOfBirth: String?
    get() = when (this) {
        is MyKad -> dateOfBirth
        is Passport -> dateOfBirth
        else -> null
    }

val Document.gender: Gender?
    get() = when (this) {
        is MyKad -> gender
        is Passport -> gender
        else -> null
    }

val Document.address: String?
    get() = (this as? MyKad)?.address

val Document.nationality: String?
    get() = when (this) {
        is MyKad -> nationality
        is Passport -> nationality
        else -> null
    }
