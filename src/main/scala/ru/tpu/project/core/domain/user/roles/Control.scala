package ru.tpu.project.core.domain.user.roles

import ru.tpu.project.core.domain.user.roles.student.School

trait Control extends Role:
    def schools: Set[School]