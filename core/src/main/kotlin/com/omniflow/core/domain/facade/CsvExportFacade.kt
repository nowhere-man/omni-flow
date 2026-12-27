package com.omniflow.core.domain.facade

import com.omniflow.core.domain.model.CsvExportRequest
import com.omniflow.core.domain.model.CsvExportResult

interface CsvExportFacade {
    suspend fun export(request: CsvExportRequest = CsvExportRequest()): Result<CsvExportResult>
}
