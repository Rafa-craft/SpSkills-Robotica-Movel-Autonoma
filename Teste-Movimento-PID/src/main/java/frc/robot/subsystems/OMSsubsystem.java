/*----------------------------------------------------------------------------*/
/* Copyright (c) 2019 FIRST. All Rights Reserved.                             */
/* Open Source Software - may be modified and shared by FRC teams. The code   */
/* must be accompanied by the FIRST BSD license file in the root directory of */
/* the project.                                                               */
/*----------------------------------------------------------------------------*/

package frc.robot.subsystems;

import com.studica.frc.Servo;
import com.studica.frc.Titan;

import edu.wpi.first.wpilibj.DigitalInput;

import edu.wpi.first.wpilibj.controller.ElevatorFeedforward;
import edu.wpi.first.wpilibj.controller.PIDController;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.SubsystemBase;
import frc.robot.Constants.OMSConstants;

public class OMSsubsystem extends SubsystemBase {

  //Declarando motores e encoder
  private final Titan.Motor elevatorMotor;
  private final Titan.Encoder elevatorEncoder;
  //Servos
  private final Servo grapper;
  private final Servo neckServo;

  //Sensores de Fim de Curso (Portas DIO da VMX-pi)
  private DigitalInput bottomLimitSwitch;
  private DigitalInput topLimitSwitch;

  // 3. Controle de Posição e Gravidade
  private final PIDController pid = new PIDController(OMSConstants.kP, OMSConstants.kI, OMSConstants.kD);
  private final ElevatorFeedforward feedforward = new ElevatorFeedforward(0.0, OMSConstants.kG, 0.0);
  /**
   * Creates a new OMSsubsystem.
   */
  public OMSsubsystem(Titan titan) {
    elevatorMotor = titan.getMotor(OMSConstants.kMotor4Channel);

    elevatorEncoder = titan.getEncoder(OMSConstants.kEncoder4Channel,OMSConstants.kMetersPerTick);
    
    grapper = new Servo(OMSConstants.KGrapperChannel);
    neckServo = new Servo(OMSConstants.KneckServoChannel);

    bottomLimitSwitch = new DigitalInput(OMSConstants.bottomLimitSwitch);
    topLimitSwitch = new DigitalInput(OMSConstants.topLimitSwitch);
  }

  @Override
    public void periodic() {
        // Auto-calibração: toda vez que encostar no fim de curso de baixo, zera o encoder!
        if (isAtBottom()) {
            elevatorEncoder.reset();
        } 

        // Telemetria para acompanhar no SmartDashboard
        SmartDashboard.putNumber("Elevador/Altura (m)", getHeightMeters());
        SmartDashboard.putBoolean("Elevador/Fim de Curso Inferior", isAtBottom());
        SmartDashboard.putBoolean("Elevador/Fim de Curso Superior", isAtTop()); 
    }

  public void setVoltage(double volts) 
  {
    // Trava inferior: se já bateu embaixo e tentou descer mais, corta a energia
    if (isAtBottom() && volts < 0) {
        elevatorMotor.stopMotor();
        return;
    }
    // Trava superior: se já bateu em cima e tentou subir mais, corta a energia
    if (isAtTop() && volts > 0) {
        elevatorMotor.stopMotor();
        return;
    } 
    elevatorMotor.setVoltage(volts);
  }
  /**
  * Move e mantém o elevador em uma altura alvo (em metros).
  */
  public void setTargetHeight(double targetMeters) {
      double pidOutput = pid.calculate(getHeightMeters(), targetMeters);
      double ffOutput = feedforward.calculate(0.0); // Adiciona o kG contra a gravidade
      setVoltage(pidOutput + ffOutput);
  }

  public double getHeightMeters() {
      return elevatorEncoder.getDistance();
  }

    /**
     * Nota: na VMX-pi com pull-up interno, fim de curso pressionado geralmente lê false (!get()).
     * Se os seus sensores forem normalmente fechados (NC), remova o '!'.
     */
  public boolean isAtBottom() {
    return !bottomLimitSwitch.get();
  }

  public boolean isAtTop() {
    return !topLimitSwitch.get();
  } 

  public void stop() {
    elevatorMotor.stopMotor();
    pid.reset();
  }

  public int getPulses()
  {
    return elevatorEncoder.getCount();
  }

  public void setGrapperPosition(double pos)
  {
    grapper.set(pos);
  } 
  public void setNeckServoPosition(double pos)
  {
    neckServo.set(pos);
  } 

}
