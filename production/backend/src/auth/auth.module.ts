import { Global, Module } from '@nestjs/common';
import { APP_GUARD } from '@nestjs/core';
import { CognitoJwtGuard } from './cognito-jwt.guard';

@Global()
@Module({
  providers: [{ provide: APP_GUARD, useClass: CognitoJwtGuard }],
  exports: [CognitoJwtGuard],
})
export class AuthModule {}
